package com.mahmoud.bookfinder.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.withLock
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
        var last: IOException? = null
        for (attempt in 1..3) {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 15_000
                c.readTimeout = 40_000
                c.instanceFollowRedirects = true
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) BookFinder/2.1")
                c.setRequestProperty("Accept", "application/json")
                val code = c.responseCode
                if (code in 200..299) return@withContext c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                last = IOException("HTTP $code")
                if (code < 500 && code != 429) throw last
            } catch (e: IOException) {
                last = e
            } finally {
                c.disconnect()
            }
            kotlinx.coroutines.delay(if (last?.message?.contains("429") == true) 2500L * attempt else 800L)
        }
        throw last ?: IOException("فشل الاتصال")
    }

    /** قد تأتي القيمة نصاً أو مصفوفة نصوص؛ نأخذ أول نص غير فارغ */
    private fun firstString(v: Any?): String = when (v) {
        null, JSONObject.NULL -> ""
        is JSONArray -> if (v.length() > 0) firstString(v.opt(0)) else ""
        else -> v.toString()
    }

    // ---------- مشروع غوتنبرغ (gutendex) ----------
    suspend fun gutenberg(q: String, lang: Lang): List<Book> {
        val r = gutenbergOnce(q, lang)
        return if (r.isEmpty() && lang != Lang.ALL) gutenbergOnce(q, Lang.ALL) else r
    }

    private suspend fun gutenbergOnce(q: String, lang: Lang): List<Book> {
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
    /** سجل مختصر لمحاولات البحث الأخيرة في الأرشيف (للتشخيص) */
    @Volatile var trace: String = ""

    private fun archiveUrl(query: String): String =
        "https://archive.org/advancedsearch.php?q=${enc(query)}&rows=20&page=1&output=json" +
            "&fl%5B%5D=identifier&fl%5B%5D=title&fl%5B%5D=creator&sort%5B%5D=${enc("downloads desc")}"

    private fun parseArchive(json: String): List<Book> {
        val docs = JSONObject(json).optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()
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

    /** مكتبات عربية ومدرسية */
    private val arabicSites = listOf(
        "8ghrb.com", "noor-book.com", "hindawi.org", "foulabook.com", "ketabonline.com", "kotobati.com", "bilarabiya.net",
        "waqfeya.net", "al-maktaba.org", "shamela.ws", "islamhouse.com", "alukah.net", "ketab4all.com",
        "pdfbooksfree.com", "mktbtypdf.com", "kutubpdf.net", "arab-books.com", "books-library.net", "ketabpedia.com",
        "ar.wikisource.org", "scribd.com", "dzexams.com", "ency-education.com", "ar.wikibooks.org", "al-mostafa.com",
        "archive.org", "mohamedrabeea.com", "dorar.net", "islamweb.net", "al-eman.com", "saaid.net",
        "asjp.cerist.dz", "theses.univ-oran1.dz", "kotob.com", "ar.wikipedia.org",
        "kotobarabia.com", "almeshkat.net", "alwaraq.net", "arabicebook.com", "marefa.org", "pdfcoffee.com",
        "dokumen.pub", "epdf.pub", "ebin.pub", "vdocuments.mx", "academia.edu", "alloschool.com", "tifawt.com",
        "ebook.univeyes.com", "mawdoo3.com", "diwanalarab.com", "ketabonline.com", "books.google.com", "download.pdfdrive.com",
        "pdfdrive.com", "kutubonline.com", "elkutub.com", "maktabatk.com", "ahlalhdeeth.com", "feqhweb.com", "tafsir.net",
        "almaktaba.org", "al-mawsua.com", "noor-book.net", "e-kutub.com", "bookspdf4free.com", "arabicpdf.net",
    )

    /** مكتبات عالمية مفتوحة وقانونية (إنجليزية وفرنسية وغيرها) */
    private val openSites = listOf(
        "gutenberg.org", "standardebooks.org", "manybooks.com", "feedbooks.com", "planetebook.com", "fulltextarchive.com",
        "openlibrary.org", "wikisource.org", "wikibooks.org", "free-ebooks.net", "bookboon.com", "fadedpage.com",
        "hathitrust.org", "loyalbooks.com", "openstax.org", "libretexts.org", "doabooks.org", "oapen.org",
        "core.ac.uk", "arxiv.org", "gutenberg.net.au", "authorama.com", "bartleby.com", "readanybook.com", "bookrix.com",
        "onlinebooks.library.upenn.edu", "europeana.eu", "zenodo.org", "textbookequity.org", "oercommons.org", "open.umn.edu",
        "saylor.org", "cervantesvirtual.com", "ebooks-bnr.com", "projectgutenberg.ca", "ebooksgratuits.com", "bibebook.com", "gallica.bnf.fr", "bibliotheque-numerique.tv5monde.com",
        "archive.org", "obooko.com", "bookyards.com", "freeditorial.com", "smashwords.com", "sacred-texts.com", "ccel.org",
        "marxists.org", "mises.org", "globalgrey.co.uk", "ebooks.adelaide.edu.au", "digital.library.upenn.edu",
        "bouquineux.com", "livres-gratuits.net", "pdfdrive.com", "dokumen.pub", "epdf.pub", "ebin.pub", "pdfcoffee.com",
        "vdocuments.mx", "academia.edu", "memoireonline.com", "e-library.ru",
    )

    private suspend fun getHtml(url: String): String = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 25_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
            c.setRequestProperty("Accept-Language", "ar,en;q=0.8")
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
            c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { c.disconnect() }
    }

    private fun clean(h: String): String = android.text.Html.fromHtml(h, android.text.Html.FROM_HTML_MODE_LEGACY).toString().trim()

    private fun siteOf(u: String): String = runCatching { java.net.URI(u).host.orEmpty().removePrefix("www.") }.getOrDefault("")

    private suspend fun <T> attempt(f: suspend () -> T): T? =
        try { f() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }

    private val ddgRe = Regex("""<a[^>]*class="result__a"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
    private val bingRe = Regex("""<li class="b_algo".*?<a[^>]*href="(https?://[^"]+)"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
    private val googleRe = Regex("""<a[^>]+href="((?:https?://|/url\?)[^"]+)"[^>]*>(?:(?!</a>).)*?<h3[^>]*>(.*?)</h3>""", RegexOption.DOT_MATCHES_ALL)

    private fun fixUrl(raw: String): String {
        var u = raw.replace("&amp;", "&")
        val i = u.indexOf("uddg=")
        if (i >= 0) u = java.net.URLDecoder.decode(u.substring(i + 5).substringBefore("&"), "UTF-8")
        if (u.startsWith("//")) u = "https:$u"
        if (u.startsWith("/url?") || u.contains("google.com/url?")) {
            Regex("[?&](?:q|url)=(https?[^&]+)").find(u)?.let { u = java.net.URLDecoder.decode(it.groupValues[1], "UTF-8") }
        }
        if (siteOf(u).endsWith("bing.com") && u.contains("/ck/a")) {
            Regex("[?&]u=a1([^&]+)").find(u)?.let { m ->
                runCatching {
                    u = String(android.util.Base64.decode(m.groupValues[1], android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP))
                }
            }
        }
        return u
    }

    private fun parse(re: Regex, h: String): List<Pair<String, String>> =
        re.findAll(h).map { fixUrl(it.groupValues[1]) to clean(it.groupValues[2]) }
            .filter { it.first.startsWith("http") && it.second.isNotEmpty() && !siteOf(it.first).let { x -> x.endsWith("bing.com") || x.endsWith("google.com") || x.endsWith("duckduckgo.com") } }
            .toList()

    private val anchorRe = Regex("""<a\s[^>]*?href="((?:https?://|/url\?)[^"]+)"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
    private val h3Re = Regex("""<h3[^>]*>(.*?)</h3>""", RegexOption.DOT_MATCHES_ALL)
    private val headingRe = Regex("""role="heading"[^>]*>(.*?)</""", RegexOption.DOT_MATCHES_ALL)

    /** محلل عام لصفحات نتائج Google/Bing كما يراها متصفح حقيقي */
    private fun parseAny(h: String): List<Pair<String, String>> {
        val best = LinkedHashMap<String, String>()
        anchorRe.findAll(h).forEach { m ->
            val u = fixUrl(m.groupValues[1])
            if (!u.startsWith("http")) return@forEach
            val host = siteOf(u)
            if (host.isEmpty() || host.endsWith("google.com") || host.endsWith("bing.com") || host.endsWith("duckduckgo.com") ||
                host.endsWith("gstatic.com") || host.endsWith("googleusercontent.com") || host.endsWith("microsoft.com") || host.endsWith("youtube.com")) return@forEach
            val inner = m.groupValues[2]
            val t = (h3Re.find(inner)?.groupValues?.get(1) ?: headingRe.find(inner)?.groupValues?.get(1))?.let(::clean)
                ?: clean(inner).take(120)
            if (t.length < 6) return@forEach
            val old = best[u]
            if (old == null || (h3Re.containsMatchIn(inner) && t.length > old.length)) best[u] = t
        }
        return best.map { it.key to it.value }
    }

    private val webMutex = kotlinx.coroutines.sync.Mutex()
    private val webCache = HashMap<String, List<Pair<String, String>>>()

    /** بحث الويب الأساسي: Google عبر متصفح حقيقي (استعلامان متوازيان) ثم Bing ثم الاتصال البسيط */
    @Volatile var webTrace: String = ""

    private const val SERP_JS = "(function(){var out=[];var as=document.querySelectorAll('a');for(var i=0;i<as.length;i++){var a=as[i];var href=a.href||'';if(href.indexOf('http')!==0)continue;var h=a.querySelector('h3,h2,[role=heading]');var p=a.parentElement;var hh=0;var t='';if(h){hh=1;t=h.innerText;}else if(p&&(p.tagName=='H2'||p.tagName=='H3')){hh=1;t=a.innerText;}else{t=a.innerText||'';}out.push([href,(t||'').trim().substring(0,160),hh]);}var hs=document.querySelectorAll('h3');for(var j=0;j<hs.length;j++){var c=hs[j].closest('a');if(!c){var pa=hs[j].parentElement;for(var k=0;k<3&&pa&&!c;k++){c=pa.querySelector('a[href]');pa=pa.parentElement;}}if(c&&c.href&&c.href.indexOf('http')===0)out.push([c.href,(hs[j].innerText||'').trim().substring(0,160),1]);}return JSON.stringify({t:document.title,n:as.length,h:document.querySelectorAll('h3').length,r:out});})()"

    /** Google بنسخته البسيطة يعطي روابط /goto?url=...: نتبع التحويل لنعرف الوجهة الحقيقية */
    private suspend fun resolveRedirect(u: String): String? = withContext(Dispatchers.IO) {
        var cur = u
        repeat(4) {
            val c = try { URL(cur).openConnection() as HttpURLConnection } catch (e: Exception) { return@withContext null }
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = 8_000
                c.readTimeout = 8_000
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36")
                val code = c.responseCode
                val loc = c.getHeaderField("Location")
                if (code in 300..399 && loc != null) {
                    cur = fixUrl(java.net.URI(cur).resolve(loc).toString())
                    if (!siteOf(cur).endsWith("google.com")) return@withContext cur
                } else {
                    // قد تكون صفحة وسيطة فيها الرابط
                    val body = if (code in 200..299) c.inputStream.bufferedReader().use { it.readText().take(20000) } else ""
                    val m = Regex("""href="(https?://(?!www\.google\.)[^"]+)"""").find(body)
                    return@withContext m?.groupValues?.get(1)?.replace("&amp;", "&")
                }
            } catch (e: Exception) { return@withContext null } finally { c.disconnect() }
        }
        null
    }

    private suspend fun fetchParsed(tag: String, url: String, log: StringBuilder): List<Pair<String, String>> {
        return try {
            val raw = WebFetcher.run(url, SERP_JS, 2500, 25_000, desktop = true)
            val o = org.json.JSONObject(raw)
            val arr = o.optJSONArray("r") ?: JSONArray()
            val all = ArrayList<Triple<String, String, Int>>()
            val samples = ArrayList<String>()
            val gotos = ArrayList<Triple<String, String, Int>>()
            for (i in 0 until arr.length()) {
                val e = arr.getJSONArray(i)
                if (e.optInt(2) == 1 && samples.size < 3) samples += e.getString(0).removePrefix("https://").take(48)
                val u = fixUrl(e.getString(0))
                val host = siteOf(u)
                val t = e.getString(1).trim()
                if (t.length < 4 || !u.startsWith("http") || host.isEmpty()) continue
                if (host.endsWith("google.com") && u.contains("/goto?") && e.optInt(2) == 1) { gotos += Triple(u, t, 1); continue }
                if (host.endsWith("google.com") || host.endsWith("bing.com") || host.endsWith("gstatic.com") ||
                    host.endsWith("googleusercontent.com") || host.endsWith("microsoft.com") || host.endsWith("youtube.com") || host.endsWith("duckduckgo.com")) continue
                all += Triple(u, t, e.optInt(2))
            }
            if (gotos.isNotEmpty()) {
                val resolved = coroutineScope {
                    gotos.distinctBy { it.first }.take(15).map { g -> async { resolveRedirect(g.first)?.let { Triple(it, g.second, 1) } } }.awaitAll().filterNotNull()
                }
                all += resolved
                log.append("[goto: ${gotos.size}→${resolved.size}]")
            }
            val heads = all.filter { it.third == 1 }
            val chosen = (if (heads.isNotEmpty()) heads else all).distinctBy { it.first }
            log.append("[$tag: «${o.optString("t").take(25)}» a=${o.optInt("n")} h=${o.optInt("h")} → ${chosen.size}${if (chosen.isEmpty() && samples.isNotEmpty()) " ع:" + samples.joinToString(" | ") else ""}]")
            chosen.map { it.first to it.second }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            log.append("[$tag: فشل ${e.message ?: e.javaClass.simpleName}]")
            emptyList()
        }
    }

    /** بحث الويب الأساسي: Google عبر متصفح حقيقي (استعلامان متوازيان) ثم Bing ثم الاتصال البسيط */
    private suspend fun webAll(q: String): List<Pair<String, String>> = webMutex.withLock {
        webCache[q]?.let { return@withLock it }
        val log = StringBuilder()
        val res = ArrayList<Pair<String, String>>()
        coroutineScope {
            val ar = q.any { it in '\u0600'..'\u06FF' }
            listOf("\"$q\" filetype:pdf", if (ar) "تحميل كتاب $q pdf" else "$q pdf free download", "$q pdf").mapIndexed { i, qq ->
                async { fetchParsed("g${i + 1}", "https://www.google.com/search?q=${enc(qq)}&hl=ar&num=20", log) }
            }.awaitAll().forEach { res += it }
        }
        if (res.size < 6) res += fetchParsed("bing", "https://www.bing.com/search?q=${enc("$q pdf")}&setlang=ar", log)
        if (res.size < 3) {
            val h = engineHttp("$q pdf")
            log.append("[http: ${h.size}]")
            res += h
        }
        val out = res.distinctBy { it.first }
        webTrace = log.toString()
        if (out.isNotEmpty()) webCache[q] = out
        out
    }

    private fun isKnown(u: String): Boolean = siteOf(u).let { h -> (arabicSites + openSites).any { h == it || h.endsWith(".$it") } }

    /** محركات البحث باتصال سريع: DuckDuckGo ثم Bing */
    private suspend fun engineHttp(query: String): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        attempt { parse(ddgRe, getHtml("https://html.duckduckgo.com/html/?q=${enc(query)}")) }?.let { out += it }
        if (out.size < 3) attempt { parse(bingRe, getHtml("https://www.bing.com/search?q=${enc(query)}&setlang=ar")) }?.let { out += it }
        return out
    }

    /** متصفح حقيقي مخفي (للحالات التي تحجب فيها المواقع الاتصال البسيط): Bing ثم Google */
    private suspend fun engineWeb(query: String): List<Pair<String, String>> {
        attempt { parse(bingRe, WebFetcher.html("https://www.bing.com/search?q=${enc(query)}&setlang=ar")) }?.let { if (it.isNotEmpty()) return it }
        attempt { parse(googleRe, WebFetcher.html("https://www.google.com/search?q=${enc(query)}&hl=ar&num=20", 1200)) }?.let { if (it.isNotEmpty()) return it }
        return emptyList()
    }

    private fun toBook(url: String, title: String): Book {
        val host = siteOf(url)
        val pdf = url.lowercase(Locale.ROOT).substringBefore("?").endsWith(".pdf")
        return Book(
            key = "web:$url", title = title, author = host, cover = null,
            links = listOf(if (pdf) DownloadLink("PDF", url, main = true) else DownloadLink("فتح صفحة الكتاب", url, main = true, page = true)),
            resolveUrl = if (pdf) null else url,
        )
    }

    /** بحث مقيّد بقائمة مواقع، بمجموعات متوازية ثم متصفح مخفي إن لم يظهر شيء */
    private suspend fun siteSearch(q: String, sites: List<String>): List<Pair<String, String>> = coroutineScope {
        val groups = sites.chunked(9)
        val http = groups.map { g -> async { engineHttp("$q (" + g.joinToString(" OR ") { "site:$it" } + ")") } }.awaitAll().flatten()
        fun keep(l: List<Pair<String, String>>) = l.filter { (u, _) -> siteOf(u).let { h -> sites.any { h == it || h.endsWith(".$it") } } }
        var res = keep(http)
        if (res.size < 3) res = res + keep(engineWeb("$q (" + sites.take(8).joinToString(" OR ") { "site:$it" } + ")"))
        res.distinctBy { it.first }.take(30)
    }

    private fun inSites(u: String, sites: List<String>) = siteOf(u).let { h -> sites.any { x -> h == x || h.endsWith(".$x") } }

    suspend fun arabic(q: String, match: String = q): List<Book> = coroutineScope {
        val a = async { webAll(q).filter { inSites(it.first, arabicSites) } }
        val b = async { siteSearch(q, arabicSites) }
        directBooks(match, (a.await() + b.await()).distinctBy { it.first }, 14)
    }

    suspend fun openLibs(q: String, match: String = q): List<Book> = coroutineScope {
        val a = async { webAll(q).filter { inSites(it.first, openSites) } }
        val b = async { siteSearch(q, openSites) }
        directBooks(match, (a.await() + b.await()).distinctBy { it.first }, 14)
    }

    /** نتائج الويب العامة (كل المواقع)، المعروف منها كمكتبات أولاً */
    suspend fun web(q: String, match: String = q): List<Book> {
        val r = webAll(q)
        return directBooks(match, r.filter { isKnown(it.first) } + r.filterNot { isKnown(it.first) }, 16)
    }

    // ---------- روابط تحميل مباشرة فقط، ومطابقة للكتاب المطلوب ----------
    private fun fileName(u: String): String {
        val last = u.substringBefore('?').substringBefore('#').substringAfterLast('/')
        val dec = runCatching { java.net.URLDecoder.decode(last, "UTF-8") }.getOrDefault(last)
        return norm(dec.replace(Regex("\\.(pdf|epub|mobi)$", RegexOption.IGNORE_CASE), "").replace(Regex("[-_.+]"), " "))
    }

    /** من ملفات الصفحة نُبقي ما يطابق اسمه الكتاب المطلوب؛ وإن لم يطابق اسم أي ملف فالملف الرئيسي للصفحة إن كانت الصفحة مطابقة */
    private fun filterFiles(files: List<Pair<String, String>>, core: List<String>, pageMatches: Boolean): List<Pair<String, String>> {
        if (files.isEmpty()) return files
        val sc = files.map { (u, _) -> val n = fileName(u); core.count { has(n, it) } }
        val max = sc.max()
        return when {
            max > 0 && max * 2 >= core.size -> files.filterIndexed { i, _ -> sc[i] == max }.take(3)
            pageMatches -> files.take(1)
            else -> emptyList()
        }
    }

    private suspend fun resolveToBook(u: String, title: String, core: List<String>): Book? {
        val isFile = fileExt.containsMatchIn(u.lowercase(Locale.ROOT).substringBefore('#'))
        val tn = norm(title + " " + fileName(u))
        // الصفحة أو الملف لا يطابق الطلب: لا نأخذ منه شيئاً (يمنع تحميل كتب أخرى)
        if (core.count { has(tn, it) } * 4 < core.size * 3) return null
        val files: List<Pair<String, String>> = if (isFile) {
            listOfNotNull(checkFile(u))
        } else {
            val cached = withContext(Dispatchers.IO) { Store.getFiles("raw:$u") }
            val raw = if (cached != null) cached.map { it.url to it.size } else {
                var ok = findFiles(u, false, 1)
                if (ok.isEmpty()) ok = findFiles(u, true, 1)
                if (ok.isNotEmpty()) withContext(Dispatchers.IO) { Store.putFiles("raw:$u", ok.map { DownloadLink("", it.first, size = it.second) }) }
                ok
            }
            filterFiles(raw, core, true)
        }
        if (files.isEmpty()) return null
        val links = files.mapIndexed { i, (fu, size) -> DownloadLink(fileLabel(fu), fu, main = i == 0, size = size) }
        return Book(key = "web:$u", title = title.ifEmpty { fileName(u) }, author = siteOf(u), cover = null, links = links)
    }

    /** يحوّل المرشّحين إلى كتب بروابط ملفات موثّقة فقط، الأقرب للطلب أولاً */
    private suspend fun directBooks(match: String, cands: List<Pair<String, String>>, limit: Int): List<Book> = coroutineScope {
        val core = coreTokens(match)
        if (core.isEmpty()) return@coroutineScope emptyList()
        fun score(p: Pair<String, String>): Int { val h = norm(p.second + " " + fileName(p.first)); return core.count { has(h, it) } }
        val sem = kotlinx.coroutines.sync.Semaphore(4)
        val out = cands.distinctBy { it.first }.sortedByDescending(::score).take(limit).map { (u, t) ->
            async {
                sem.acquire()
                try {
                    kotlinx.coroutines.withTimeoutOrNull(35_000) {
                        try { resolveToBook(u, t, core) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
                    }
                } finally { sem.release() }
            }
        }.awaitAll().filterNotNull()
        out.distinctBy { it.links.first().url }
    }

    // ---------- استخراج رابط الملف المباشر من صفحة كتاب ----------
    private val attrRe = Regex("""(?:href|src|data-url|data-href|data-link|content)\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val fileExt = Regex("""\.(pdf|epub|mobi)(?:$|[?#])""", RegexOption.IGNORE_CASE)

    private val scriptRe = Regex("""https?://[^\s"'<>\\]+?\.(?:pdf|epub)(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)

    private fun pdfCandidates(h: String, base: String): List<String> {
        if (h.isEmpty()) return emptyList()
        val exts = LinkedHashSet<String>()
        val others = LinkedHashSet<String>()
        attrRe.findAll(h.replace("\\/", "/")).forEach { m ->
            val raw = m.groupValues[1].replace("&amp;", "&").trim()
            if (raw.startsWith("#") || raw.startsWith("javascript") || raw.startsWith("mailto")) return@forEach
            val u = runCatching { java.net.URI(base).resolve(raw.replace(" ", "%20")).toString() }.getOrNull() ?: return@forEach
            if (!u.startsWith("http")) return@forEach
            val l = u.lowercase(Locale.ROOT)
            when {
                fileExt.containsMatchIn(l) -> exts += u
                (l.contains("download") || l.contains("/dl/") || l.contains("attachment")) &&
                    !Regex("""\.(css|js|png|jpe?g|gif|webp|svg|ico|woff2?)(\?|$)""").containsMatchIn(l) -> others += u
            }
        }
        scriptRe.findAll(h.replace("\\/", "/")).forEach { exts += it.value.replace("&amp;", "&") }
        return (exts + others).toList()
    }

    private fun sizeText(n: Long): String = when {
        n >= 1_048_576 -> String.format(Locale.US, "%.1f MB", n / 1_048_576.0)
        n >= 1024 -> "${n / 1024} KB"
        else -> ""
    }

    /** يتحقق أن الرابط ملف فعلي (وليس صفحة HTML) ويعيد حجمه */
    private suspend fun checkFile(u: String): Pair<String, String>? = withContext(Dispatchers.IO) {
        val c = try { URL(u).openConnection() as HttpURLConnection } catch (e: Exception) { return@withContext null }
        try {
            c.requestMethod = "HEAD"
            c.connectTimeout = 8_000
            c.readTimeout = 8_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
            val code = c.responseCode
            val type = (c.contentType ?: "").lowercase(Locale.ROOT)
            if (code in 200..299 && (type.contains("pdf") || type.contains("epub") || type.contains("octet-stream") || type.contains("mobi") || type.contains("zip")))
                u to sizeText(c.contentLengthLong)
            else if (code in 200..299 && type.contains("html")) null
            else if (fileExt.containsMatchIn(u.lowercase(Locale.ROOT))) u to ""
            else null
        } catch (e: Exception) {
            if (fileExt.containsMatchIn(u.lowercase(Locale.ROOT))) u to "" else null
        } finally { c.disconnect() }
    }

    private fun fileLabel(u: String): String = when {
        u.lowercase(Locale.ROOT).contains(".epub") -> "EPUB"
        u.lowercase(Locale.ROOT).contains(".mobi") -> "MOBI"
        else -> "PDF"
    }

    private suspend fun findFiles(url: String, useWeb: Boolean, depth: Int): List<Pair<String, String>> {
        val h = (if (useWeb) attempt { WebFetcher.html(url, 2000, 20_000, true) } else attempt { getHtml(url) }) ?: ""
        val cands = pdfCandidates(h, url)
        var ok = verify(cands)
        if (ok.isEmpty() && depth > 0) {
            val pages = cands.filter { !fileExt.containsMatchIn(it.lowercase(Locale.ROOT)) && it != url }.take(3)
            for (p in pages) {
                ok = findFiles(p, useWeb, depth - 1)
                if (ok.isNotEmpty()) break
            }
        }
        return ok
    }

    suspend fun resolvePage(url: String): List<DownloadLink> {
        withContext(Dispatchers.IO) { Store.getFiles(url) }?.let { if (it.isNotEmpty()) return it }
        var ok = findFiles(url, false, 1)
        if (ok.isEmpty()) ok = findFiles(url, true, 1)
        val page = DownloadLink("صفحة الكتاب", url, page = true)
        if (ok.isEmpty()) return listOf(page)
        val links = ok.take(4).mapIndexed { i, (u, size) -> DownloadLink(fileLabel(u), u, main = i == 0, size = size) } + page
        withContext(Dispatchers.IO) { Store.putFiles(url, links) }
        return links
    }

    private suspend fun verify(c: List<String>): List<Pair<String, String>> = coroutineScope {
        c.take(8).map { async { checkFile(it) } }.awaitAll().filterNotNull()
    }

    /** OAPEN: كتب علمية أكاديمية مفتوحة */
    suspend fun oapen(q: String): List<Book> {
        val arr = JSONArray(getJson("https://library.oapen.org/rest/search?query=${enc(q)}&expand=metadata,bitstreams&limit=15"))
        val out = ArrayList<Book>()
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val title = item.optString("name")
            if (title.isEmpty()) continue
            var author = ""
            item.optJSONArray("metadata")?.let { m ->
                for (j in 0 until m.length()) { val o = m.getJSONObject(j); if (o.optString("key") == "dc.contributor.author") { author = o.optString("value"); break } }
            }
            val links = ArrayList<DownloadLink>()
            item.optJSONArray("bitstreams")?.let { bs ->
                for (j in 0 until bs.length()) {
                    val o = bs.getJSONObject(j)
                    if (o.optString("mimeType").contains("pdf") && links.isEmpty()) {
                        val rl = o.optString("retrieveLink")
                        if (rl.isNotEmpty()) links += DownloadLink("PDF", "https://library.oapen.org$rl", main = true)
                    }
                }
            }
            if (links.isEmpty()) {
                val h = item.optString("handle")
                if (h.isNotEmpty()) links += DownloadLink("فتح صفحة الكتاب", "https://library.oapen.org/handle/$h", main = true, page = true)
            }
            if (links.isNotEmpty()) out += Book("oapen:$title", title, author, null, links)
        }
        return out
    }

    private val cache = java.util.concurrent.ConcurrentHashMap<String, List<Book>>()

    /** نقطة الدخول الموحّدة: مخزن مؤقت + تصفية + ترتيب بالأقرب */
    suspend fun search(s: Source, q: String, l: Lang, author: String = ""): List<Book> {
        if (s == Source.SCHOOL) return QueryParser.school(q)?.let { school(it) } ?: emptyList()
        val a = author.trim()
        val key = "${s.name}|${l.name}|${norm(q)}|${norm(a)}"
        cache[key]?.let { return it }
        withContext(Dispatchers.IO) { Store.getBooks(key) }?.let { if (it.isNotEmpty()) { cache[key] = it; return it } }
        val qa = if (a.isEmpty()) q else "$q $a"
        val raw = when (s) {
            Source.SCHOOL -> emptyList()
            Source.ARCHIVE -> archive(q, l, a)
            Source.GUTENBERG -> gutenberg(qa, l)
            Source.GOOGLE -> google(if (a.isEmpty()) q else "$q inauthor:\"$a\"", l)
            Source.ARABIC -> arabic(qa, q)
            Source.WEB -> web(qa, q)
            Source.OAPEN -> oapen(qa)
            Source.OPEN -> openLibs(qa, q)
        }
        // نتائج الويب العامة: Google رتّبها بالصلة أصلاً، فلا نصفّيها بصرامة (نكتفي بالترتيب)
        var r = if (s == Source.WEB || s == Source.ARABIC || s == Source.OPEN) rankOnly(q, raw) else relevant(q, raw)
        // روابط التحميل المباشرة فقط: لا نعرض كتاباً ليس له إلا صفحة
        if (s != Source.ARCHIVE) r = r.filter { b -> b.archiveId != null || b.links.any { !it.page } }
        if (a.isNotEmpty()) {
            val at = norm(a).split(" ").filter { it.isNotEmpty() }.map { if (it.startsWith("ال") && it.length > 4) it.substring(2) else it }
            fun ah(b: Book): Int { val h = norm(b.title + " " + b.author); return at.count { has(h, it) } }
            if (s == Source.ARCHIVE || s == Source.GUTENBERG || s == Source.GOOGLE) {
                val m = r.filter { ah(it) > 0 }
                if (m.isNotEmpty()) r = m
            }
            r = r.sortedByDescending { ah(it) }
        }
        if (r.isNotEmpty()) {
            cache[key] = r
            withContext(Dispatchers.IO) { Store.putBooks(key, r) }
        }
        return r
    }

    /** صيغة بديلة للطلب: بلا كلمات عامة ولا «ال» التعريف */
    fun variant(q: String): String? {
        val v = q.split(" ").filter { it.isNotBlank() && it.lowercase(Locale.ROOT) !in stopWords }
            .joinToString(" ") { if (it.startsWith("ال") && it.length > 4) it.substring(2) else it }
        return v.takeIf { it.isNotBlank() && it != q }
    }

    internal fun norm(x: String): String = x.lowercase(Locale.ROOT)
        .replace(Regex("[\\u064B-\\u065F\\u0640]"), "")
        .replace(Regex("[أإآ]"), "ا").replace('ى', 'ي').replace('ة', 'ه').replace('ؤ', 'و').replace('ئ', 'ي')
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    /** هل الفرق بين الكلمتين حرف واحد على الأكثر؟ (تسامح مع أخطاء الإملاء) */
    private fun lev1(a: String, b: String): Boolean {
        if (a == b) return true
        if (Math.abs(a.length - b.length) > 1) return false
        var i = 0; var j = 0; var diff = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) { i++; j++ } else {
                if (++diff > 1) return false
                when { a.length > b.length -> i++; a.length < b.length -> j++; else -> { i++; j++ } }
            }
        }
        return diff + (a.length - i) + (b.length - j) <= 1
    }

    /** الكلمة موجودة في النص كما هي، أو بفرق حرف واحد (للكلمات الطويلة) */
    private fun has(h: String, t: String): Boolean = h.contains(t) || (t.length >= 5 && h.split(' ').any { lev1(it, t) })

    /** كلمات الطلب الجوهرية: بلا الكلمات العامة ولا «ال» التعريف */
    private fun coreTokens(q: String): List<String> {
        val sw = stopWords.map(::norm).toSet()
        val toks = norm(q).split(" ").filter { it.isNotEmpty() }
        return toks.filter { it !in sw }.ifEmpty { toks }.map { if (it.startsWith("ال") && it.length > 4) it.substring(2) else it }
    }

    /** ترتيب فقط بلا حذف: الأقرب للكلمات أولاً */
    fun rankOnly(q: String, books: List<Book>): List<Book> {
        val core = norm(q).split(" ").filter { it.isNotEmpty() }
            .map { if (it.startsWith("ال") && it.length > 4) it.substring(2) else it }
        if (core.isEmpty()) return books
        fun hits(b: Book): Int {
            val h = norm(b.title + " " + b.author)
            return core.count { has(h, it) } * 10 + (if (b.links.firstOrNull()?.page == false) 3 else 0)
        }
        return books.sortedByDescending { hits(it) }
    }

    /** يُبقي الكتب التي يحوي عنوانها/مؤلفها كل كلمات الطلب (غير العامة) مرتّبة بالأقرب؛ وإن لم يوجد شيء فما يطابق نصف الكلمات */
    fun relevant(q: String, books: List<Book>): List<Book> {
        val sw = stopWords.map(::norm).toSet()
        val toks = norm(q).split(" ").filter { it.isNotEmpty() }
        val core = toks.filter { it !in sw }.ifEmpty { toks }
            .map { if (it.startsWith("ال") && it.length > 4) it.substring(2) else it }
        if (core.isEmpty()) return books
        val phrase = core.joinToString(" ")
        fun hits(b: Book): Int { val h = norm(b.title + " " + b.author); return core.count { has(h, it) } }
        fun score(b: Book): Int {
            val t = norm(b.title)
            return hits(b) * 10 + (if (t.contains(phrase)) 20 else 0) + (if (t.removePrefix("ال") == phrase) 40 else 0)
        }
        val full = books.filter { hits(it) == core.size }
        if (full.isNotEmpty()) return full.sortedByDescending { score(it) }
        val need = maxOf((core.size + 1) / 2, 1)
        return books.filter { hits(it) >= need }.sortedByDescending { score(it) }
    }

    private val stopWords = setOf("كتاب", "الكتاب", "رواية", "تحميل", "كتب", "pdf", "book", "books", "download", "livre", "télécharger")

    /** يجمع نتائج عدة صيغ بحث (من الأدق إلى الأوسع) بلا تكرار، ثم Open Library إن كانت النتائج قليلة */
    suspend fun archive(q: String, lang: Lang, author: String = ""): List<Book> {
        val t = q.replace(Regex("[\"()\\[\\]:/\\\\]"), " ").replace(Regex("\\s+"), " ").trim()
        if (t.isEmpty()) return emptyList()
        val toks = t.split(" ").filter { it.isNotEmpty() }
        val coreToks = toks.filter { it.lowercase(Locale.ROOT) !in stopWords }.ifEmpty { toks }
        val core = coreToks.joinToString(" ")
        val base = "mediatype:texts AND -access-restricted-item:true"
        val langQ = if (lang.archive != null) " AND (language:${lang.archive} OR language:${lang.archiveName} OR language:${lang.gutenberg})" else ""
        fun strict(x: String) = "(title:(\"$x\") OR creator:(\"$x\"))"
        fun allWords(ws: List<String>) = ws.joinToString(" AND ").let { "(title:($it) OR creator:($it) OR subject:($it))" }
        fun anyWords(x: String) = "(title:($x) OR creator:($x) OR subject:($x) OR description:($x))"

        val queries = ArrayList<String>()
        val au = author.replace(Regex("[\"()\\[\\]:/\\\\]"), " ").trim()
        if (au.isNotEmpty()) {
            queries += "(title:(\"${core}\")) AND (creator:($au)) AND $base$langQ"
            queries += "(title:($core) AND creator:($au)) AND $base"
        }
        queries += "${strict(t)} AND $base$langQ"
        if (core != t) queries += "${strict(core)} AND $base$langQ"
        queries += "${allWords(coreToks)} AND $base$langQ"
        if (langQ.isNotEmpty()) {
            queries += "${strict(core)} AND $base"
            queries += "${allWords(coreToks)} AND $base"
        }
        queries += "${anyWords(core)} AND $base$langQ"
        if (langQ.isNotEmpty()) queries += "${anyWords(core)} AND $base"

        val found = LinkedHashMap<String, Book>()
        var ok = false
        var lastErr: Exception? = null
        val log = StringBuilder()
        var n = 0
        for (qq in queries) {
            if (found.size >= 12) break
            n++
            try {
                val r = parseArchive(getJson(archiveUrl(qq)))
                ok = true
                log.append("[$n:${r.size}]")
                r.forEach { found.putIfAbsent(it.key, it) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                lastErr = e
                log.append("[$n:${e.message ?: e.javaClass.simpleName}]")
            }
        }
        if (found.size < 5) {
            for (l in listOf(lang, Lang.ALL).distinct()) {
                try {
                    val r = openLibrary(core, l)
                    ok = true
                    log.append("[ol:${r.size}]")
                    r.forEach { found.putIfAbsent(it.key, it) }
                    if (found.size >= 5) break
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastErr = e
                    log.append("[ol:${e.message ?: e.javaClass.simpleName}]")
                }
            }
        }
        trace = log.toString()
        if (found.isEmpty() && !ok && lastErr != null) throw lastErr
        return found.values.take(20)
    }

    /** Open Library: كتب لها نسخة نصية كاملة في أرشيف الإنترنت (معرّف ia) */
    suspend fun openLibrary(q: String, lang: Lang): List<Book> {
        var u = "https://openlibrary.org/search.json?q=${enc(q)}&has_fulltext=true&limit=20&fields=key,title,author_name,ia,cover_i"
        lang.archive?.let { u += "&language=$it" }
        val docs = JSONObject(getJson(u)).optJSONArray("docs") ?: return emptyList()
        val out = ArrayList<Book>()
        val seen = HashSet<String>()
        for (i in 0 until docs.length()) {
            val d = docs.getJSONObject(i)
            val ia = firstString(d.opt("ia"))
            if (ia.isEmpty() || !seen.add(ia)) continue
            val cid = d.optLong("cover_i", 0L)
            out += Book(
                key = "archive:$ia",
                title = d.optString("title").ifEmpty { ia },
                author = firstString(d.opt("author_name")),
                cover = if (cid > 0) "https://covers.openlibrary.org/b/id/$cid-M.jpg" else "https://archive.org/services/img/${encPath(ia)}",
                links = emptyList(),
                archiveId = ia,
            )
        }
        return out
    }

    /** روابط الملفات المباشرة لكتاب في الأرشيف: PDF ثم EPUB ثم MOBI ثم DJVU (4 كحد أقصى) */
    suspend fun archiveFiles(id: String): List<DownloadLink> {
        withContext(Dispatchers.IO) { Store.getFiles(id) }?.let { if (it.isNotEmpty()) return it }
        val r = archiveFilesNet(id)
        if (r.isNotEmpty()) withContext(Dispatchers.IO) { Store.putFiles(id, r) }
        return r
    }

    private suspend fun archiveFilesNet(id: String): List<DownloadLink> {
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

    // ---------- الكتب المدرسية ----------
    /** مجموعات كتب مدرسية جزائرية في أرشيف الإنترنت، بمفتاح السنة الابتدائية */
    private val schoolSets = mapOf(
        2 to "books-for-the-second-year-of-primary-algerian",
        4 to "books-for-the-fourth-year-of-primary-algerian",
    )

    private val foreign = listOf("الصف", "الازهر", "مصر", "سعودي", "عراق", "سوري", "اردن", "مغرب", "يمن", "ليبي")

    private suspend fun schoolSet(year: Int, id: String, q: SchoolQuery): List<Book> {
        val d = JSONObject(getJson("https://archive.org/metadata/${encPath(id)}"))
        val files = d.optJSONArray("files") ?: return emptyList()
        val out = ArrayList<Book>()
        for (i in 0 until files.length()) {
            val f = files.getJSONObject(i)
            val name = f.optString("name")
            if (!name.endsWith(".pdf", true) || name.endsWith("_text.pdf", true)) continue
            val title = name.substringAfterLast('/').dropLast(4)
            val n = norm(title)
            if (q.subject != null && q.subject.keys.none { n.contains(it) }) continue
            val bytes = f.optString("size").toLongOrNull()
            val url = "https://archive.org/download/${encPath(id)}/" + name.split('/').joinToString("/") { encPath(it) }
            val size = if (bytes != null) String.format(Locale.US, "%.1f م.ب", bytes / 1048576.0) else ""
            out += Book(
                key = "school:$id/$name",
                title = "$title — السنة ${QueryParser.yearNames[year - 1]} ابتدائي",
                author = "كتاب مدرسي جزائري",
                cover = null,
                links = listOf(DownloadLink("PDF", url, main = true, size = size)),
            )
        }
        return out
    }

    /** بحث في عناوين الأرشيف ثم تصفية صارمة بالطور والسنة والمادة */
    private suspend fun schoolSearch(q: SchoolQuery): List<Book> {
        val parts = ArrayList<String>()
        q.subject?.let { parts += "title:(${it.search})" }
        if (q.stage > 0) parts += "title:(${q.stageName} OR ال${q.stageName})"
        if (q.year > 0) parts += "title:(${q.yearName} OR ${q.yearName.removePrefix("ال")} OR ${q.year})"
        parts += "mediatype:texts AND -access-restricted-item:true"
        val stageKey = when (q.stage) { 1 -> "ابتداي"; 2 -> "متوسط"; 3 -> "ثانوي"; else -> "" }
        val yearKey = norm(q.yearName.removePrefix("ال"))
        return parseArchive(getJson(archiveUrl(parts.joinToString(" AND "))))
            .filter { b ->
                val n = norm(b.title)
                val words = n.split(" ")
                (stageKey.isEmpty() || n.contains(stageKey)) &&
                    (q.year == 0 || n.contains(yearKey) || q.year.toString() in words) &&
                    (q.subject == null || q.subject.keys.any { n.contains(it) }) &&
                    foreign.none { it in n }
            }
            .sortedByDescending { norm(it.title).contains("جزاير") }
    }

    suspend fun school(q: SchoolQuery): List<Book> {
        val out = ArrayList<Book>()
        var err: Exception? = null
        if (q.stage == 1) {
            for ((year, id) in schoolSets) {
                if (q.year != 0 && q.year != year) continue
                try {
                    out += schoolSet(year, id, q)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) { err = e }
            }
        }
        try {
            out += schoolSearch(q)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) { err = e }
        if (out.isEmpty()) err?.let { throw it }
        return out.distinctBy { it.key }
    }

    // ---------- كتب جوجل المجانية ----------
    suspend fun google(q: String, lang: Lang): List<Book> {
        val r = googleOnce(q, lang)
        return if (r.isEmpty() && lang != Lang.ALL) googleOnce(q, Lang.ALL) else r
    }

    private suspend fun googleOnce(q: String, lang: Lang): List<Book> {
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
