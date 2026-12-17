package com.mahmoud.bookfinder.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** المصادر الثلاثة، منقولة بنفس منطق index.html */
object BookRepo {
    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    /** مثل encodeURIComponent: المسافة %20 وليست + */
    private fun encPath(s: String): String = enc(s).replace("+", "%20")

    private suspend fun getJson(url: String): String = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 25_000
            c.setRequestProperty("User-Agent", "BookFinder/2.0 (Android)")
            c.setRequestProperty("Accept", "application/json")
            val code = c.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    /** قد تأتي القيمة نصاً أو مصفوفة نصوص؛ نأخذ أول نص غير فارغ */
    private fun firstString(v: Any?): String = when (v) {
        null, JSONObject.NULL -> ""
        is JSONArray -> if (v.length() > 0) firstString(v.opt(0)) else ""
        else -> v.toString()
    }

    // ---------- مشروع غوتنبرغ (gutendex) ----------
    suspend fun gutenberg(q: String, lang: Lang): List<Book> {
        var u = "https://gutendex.com/books/?search=${enc(q)}"
        lang.gutenberg?.let { u += "&languages=$it" }
        val results = JSONObject(getJson(u)).optJSONArray("results") ?: return emptyList()
        val out = ArrayList<Book>()
        for (i in 0 until minOf(results.length(), 20)) {
            val b = results.getJSONObject(i)
            val f = b.optJSONObject("formats") ?: JSONObject()

            fun pick(prefix: String): String? {
                val keys = f.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k.startsWith(prefix)) return f.optString(k).ifEmpty { null }
                }
                return null
            }

            val links = ArrayList<DownloadLink>()
            f.optString("application/epub+zip").takeIf { it.isNotEmpty() }
                ?.let { links += DownloadLink("EPUB", it, main = true) }
            f.optString("application/pdf").takeIf { it.isNotEmpty() }
                ?.let { links += DownloadLink("PDF", it) }
            pick("text/plain")?.let { links += DownloadLink("TXT", it) }
            pick("text/html")?.let { links += DownloadLink("HTML", it) }
            if (links.isEmpty()) continue

            val authors = b.optJSONArray("authors")
            val author = authors?.optJSONObject(0)?.optString("name").orEmpty()
            out += Book(
                key = "gutenberg:${b.optInt("id", i)}",
                title = b.optString("title"),
                author = author,
                cover = f.optString("image/jpeg").ifEmpty { null },
                links = links,
            )
        }
        return out
    }

    // ---------- أرشيف الإنترنت ----------
    suspend fun archive(q: String, lang: Lang): List<Book> {
        val t = q.replace(Regex("[\"()]"), " ").trim()
        var query = "(title:(\"$t\") OR creator:(\"$t\")) AND mediatype:texts AND -access-restricted-item:true"
        lang.archive?.let { query += " AND language:$it" }
        val u = "https://archive.org/advancedsearch.php?q=${enc(query)}&rows=20&page=1&output=json" +
            "&fl%5B%5D=identifier&fl%5B%5D=title&fl%5B%5D=creator&sort%5B%5D=${enc("downloads desc")}"
        val docs = JSONObject(getJson(u)).optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()
        val out = ArrayList<Book>()
        for (i in 0 until docs.length()) {
            val b = docs.getJSONObject(i)
            val id = b.optString("identifier")
            if (id.isEmpty()) continue
            out += Book(
                key = "archive:$id",
                title = firstString(b.opt("title")).ifEmpty { id },
                author = firstString(b.opt("creator")),
                cover = "https://archive.org/services/img/${encPath(id)}",
                links = emptyList(),
                archiveId = id,
            )
        }
        return out
    }

    /** روابط الملفات المباشرة لكتاب في الأرشيف: PDF ثم EPUB ثم MOBI ثم DJVU (4 كحد أقصى) */
    suspend fun archiveFiles(id: String): List<DownloadLink> {
        val d = JSONObject(getJson("https://archive.org/metadata/${encPath(id)}"))
        val files = d.optJSONArray("files") ?: return emptyList()

        fun rank(n: String): Int = when {
            n.endsWith(".pdf", true) -> 0
            n.endsWith(".epub", true) -> 1
            n.endsWith(".mobi", true) -> 2
            n.endsWith(".djvu", true) -> 3
            else -> 9
        }

        val picked = ArrayList<JSONObject>()
        for (i in 0 until files.length()) {
            val f = files.getJSONObject(i)
            val name = f.optString("name")
            if (rank(name) < 9 && !name.endsWith("_text.pdf", true)) picked += f
        }
        return picked.sortedBy { rank(it.optString("name")) }.take(4).mapIndexed { i, f ->
            val name = f.optString("name")
            val bytes = f.optString("size").toLongOrNull()
            DownloadLink(
                label = name.substringAfterLast('.').uppercase(Locale.ROOT),
                url = "https://archive.org/download/${encPath(id)}/" + name.split('/').joinToString("/") { encPath(it) },
                main = i == 0,
                size = if (bytes != null) String.format(Locale.US, "%.1f م.ب", bytes / 1048576.0) else "",
            )
        }
    }

    // ---------- كتب جوجل المجانية ----------
    suspend fun google(q: String, lang: Lang): List<Book> {
        var u = "https://www.googleapis.com/books/v1/volumes?filter=free-ebooks&maxResults=20&q=${enc(q)}"
        lang.google?.let { u += "&langRestrict=$it" }
        val items = JSONObject(getJson(u)).optJSONArray("items") ?: return emptyList()
        val out = ArrayList<Book>()
        for (i in 0 until items.length()) {
            val b = items.getJSONObject(i)
            val v = b.optJSONObject("volumeInfo") ?: JSONObject()
            val a = b.optJSONObject("accessInfo") ?: JSONObject()
            val links = ArrayList<DownloadLink>()
            a.optJSONObject("epub")?.optString("downloadLink")?.takeIf { it.isNotEmpty() }
                ?.let { links += DownloadLink("EPUB", it, main = true) }
            a.optJSONObject("pdf")?.optString("downloadLink")?.takeIf { it.isNotEmpty() }
                ?.let { links += DownloadLink("PDF", it) }
            if (links.isEmpty()) continue
            val img = v.optJSONObject("imageLinks")
            val cover = (img?.optString("thumbnail").orEmpty().ifEmpty { img?.optString("smallThumbnail").orEmpty() })
                .replace("http://", "https://").ifEmpty { null }
            out += Book(
                key = "google:${b.optString("id", i.toString())}",
                title = v.optString("title"),
                author = firstString(v.opt("authors")),
                cover = cover,
                links = links,
            )
        }
        return out
    }
}
