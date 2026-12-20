package com.mahmoud.bookfinder.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** مخزن دائم على القرص لنتائج البحث وروابط الملفات، يبقى بعد إغلاق التطبيق */
object Store {
    private var file: File? = null
    private val books = LinkedHashMap<String, List<Book>>()
    private val files = LinkedHashMap<String, List<DownloadLink>>()

    private fun linkJson(l: DownloadLink) = JSONObject()
        .put("l", l.label).put("u", l.url).put("m", l.main).put("s", l.size).put("p", l.page)

    private fun linkOf(o: JSONObject) = DownloadLink(o.optString("l"), o.optString("u"), o.optBoolean("m"), o.optString("s"), o.optBoolean("p"))

    @Synchronized
    fun init(c: Context) {
        if (file != null) return
        val f = File(c.filesDir, "cache_v2.json")
        file = f
        runCatching {
            if (!f.exists()) return@runCatching
            val root = JSONObject(f.readText())
            root.optJSONObject("books")?.let { b ->
                b.keys().forEach { k ->
                    val arr = b.getJSONArray(k)
                    books[k] = (0 until arr.length()).map { i ->
                        val o = arr.getJSONObject(i)
                        val ls = o.optJSONArray("links") ?: JSONArray()
                        Book(
                            o.optString("key"), o.optString("title"), o.optString("author"),
                            o.optString("cover").ifEmpty { null },
                            (0 until ls.length()).map { linkOf(ls.getJSONObject(it)) },
                            o.optString("aid").ifEmpty { null },
                            o.optString("ru").ifEmpty { null },
                        )
                    }
                }
            }
            root.optJSONObject("files")?.let { fl ->
                fl.keys().forEach { k ->
                    val arr = fl.getJSONArray(k)
                    files[k] = (0 until arr.length()).map { linkOf(arr.getJSONObject(it)) }
                }
            }
        }
    }

    private var lastFile: File? = null

    /** آخر طلب بحث، ليُستعاد عند فتح التطبيق بعد إغلاقه */
    fun saveLast(q: String, author: String, lang: String, sources: List<String>) {
        val f = lastFile ?: File(file?.parentFile ?: return, "last_search.json").also { lastFile = it }
        runCatching { f.writeText(JSONObject().put("q", q).put("a", author).put("l", lang).put("s", JSONArray(sources)).toString()) }
    }

    fun loadLast(): JSONObject? {
        val f = lastFile ?: File(file?.parentFile ?: return null, "last_search.json").also { lastFile = it }
        return runCatching { if (f.exists()) JSONObject(f.readText()) else null }.getOrNull()
    }

    @Synchronized fun getBooks(k: String): List<Book>? = books[k]
    @Synchronized fun getFiles(k: String): List<DownloadLink>? = files[k]

    @Synchronized
    fun putBooks(k: String, v: List<Book>) {
        books.remove(k); books[k] = v
        while (books.size > 300) books.remove(books.keys.first())
        save()
    }

    @Synchronized
    fun putFiles(k: String, v: List<DownloadLink>) {
        files.remove(k); files[k] = v
        while (files.size > 600) files.remove(files.keys.first())
        save()
    }

    private fun save() {
        val f = file ?: return
        runCatching {
            val b = JSONObject()
            books.forEach { (k, list) ->
                b.put(k, JSONArray(list.map { x ->
                    JSONObject().put("key", x.key).put("title", x.title).put("author", x.author)
                        .put("cover", x.cover ?: "").put("aid", x.archiveId ?: "").put("ru", x.resolveUrl ?: "")
                        .put("links", JSONArray(x.links.map(::linkJson)))
                }))
            }
            val fl = JSONObject()
            files.forEach { (k, list) -> fl.put(k, JSONArray(list.map(::linkJson))) }
            val tmp = File(f.path + ".tmp")
            tmp.writeText(JSONObject().put("books", b).put("files", fl).toString())
            tmp.renameTo(f)
        }
    }
}
