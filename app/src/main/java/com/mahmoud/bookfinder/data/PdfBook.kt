package com.mahmoud.bookfinder.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** ضربة قلم/تظليل بإحداثيات نسبية (0..1) من عرض الصفحة وارتفاعها */
data class Stroke(val color: Int, val width: Float, val alpha: Float, val pts: List<Pair<Float, Float>>)

data class NoteItem(val x: Float, val y: Float, val text: String)

/** كتاب PDF مفتوح للقراءة، مع عرض الصفحات والملاحظات المحفوظة */
class PdfBook private constructor(private val file: File, val id: String, private val ctx: Context) {
    private val fd: ParcelFileDescriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(fd)
    private val mutex = Mutex()
    val pageCount: Int = renderer.pageCount
    var ratios: FloatArray = FloatArray(0)
        private set

    private val cache = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 6).toInt().coerceAtLeast(8 * 1024 * 1024),
    ) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun cached(i: Int, w: Int): Bitmap? = cache.get("$i@$w")

    private suspend fun computeRatios() = mutex.withLock {
        withContext(Dispatchers.IO) {
            val r = FloatArray(pageCount)
            var last = 1.41f
            for (i in 0 until pageCount) {
                try {
                    val p = renderer.openPage(i)
                    try { last = p.height.toFloat() / p.width.toFloat() } finally { p.close() }
                } catch (_: Exception) {
                }
                r[i] = last
            }
            ratios = r
        }
    }

    /** يرسم الصفحة بعرض w بكسل على خلفية بيضاء */
    suspend fun render(i: Int, w: Int): Bitmap {
        cached(i, w)?.let { return it }
        return mutex.withLock {
            cached(i, w) ?: withContext(Dispatchers.IO) {
                val p = renderer.openPage(i)
                try {
                    val h = (w * p.height.toFloat() / p.width.toFloat()).toInt().coerceAtLeast(1)
                    val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    b.eraseColor(android.graphics.Color.WHITE)
                    p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    cache.put("$i@$w", b)
                    b
                } finally {
                    p.close()
                }
            }
        }
    }

    fun close() {
        runCatching { renderer.close() }
        runCatching { fd.close() }
        cache.evictAll()
    }

    // ---------- الكتابة على الكتاب ----------
    private val annFile get() = File(File(ctx.filesDir, "annot").apply { mkdirs() }, "$id.json")

    fun loadAnn(): Pair<Map<Int, List<Stroke>>, Map<Int, List<NoteItem>>> {
        val s = mutableMapOf<Int, List<Stroke>>()
        val n = mutableMapOf<Int, List<NoteItem>>()
        runCatching {
            val o = JSONObject(annFile.readText())
            o.optJSONObject("s")?.let { so ->
                so.keys().forEach { k ->
                    val arr = so.getJSONArray(k)
                    s[k.toInt()] = (0 until arr.length()).map { j ->
                        val e = arr.getJSONObject(j)
                        val pa = e.getJSONArray("p")
                        Stroke(
                            e.getInt("c"), e.getDouble("w").toFloat(), e.getDouble("a").toFloat(),
                            (0 until pa.length() / 2).map { q -> pa.getDouble(q * 2).toFloat() to pa.getDouble(q * 2 + 1).toFloat() },
                        )
                    }
                }
            }
            o.optJSONObject("n")?.let { no ->
                no.keys().forEach { k ->
                    val arr = no.getJSONArray(k)
                    n[k.toInt()] = (0 until arr.length()).map { j ->
                        val e = arr.getJSONObject(j)
                        NoteItem(e.getDouble("x").toFloat(), e.getDouble("y").toFloat(), e.getString("t"))
                    }
                }
            }
        }
        return s to n
    }

    suspend fun saveAnn(strokes: Map<Int, List<Stroke>>, notes: Map<Int, List<NoteItem>>) = withContext(Dispatchers.IO) {
        runCatching {
            val o = JSONObject()
            val so = JSONObject()
            strokes.forEach { (pg, list) ->
                if (list.isEmpty()) return@forEach
                so.put(pg.toString(), JSONArray().also { arr ->
                    list.forEach { st ->
                        arr.put(JSONObject().put("c", st.color).put("w", st.width.toDouble()).put("a", st.alpha.toDouble())
                            .put("p", JSONArray().also { pa -> st.pts.forEach { pa.put(it.first.toDouble()); pa.put(it.second.toDouble()) } }))
                    }
                })
            }
            val no = JSONObject()
            notes.forEach { (pg, list) ->
                if (list.isEmpty()) return@forEach
                no.put(pg.toString(), JSONArray().also { arr ->
                    list.forEach { nt -> arr.put(JSONObject().put("x", nt.x.toDouble()).put("y", nt.y.toDouble()).put("t", nt.text)) }
                })
            }
            o.put("s", so).put("n", no)
            annFile.writeText(o.toString())
        }
    }

    // ---------- لقطة الصفحة (مع الكتابة ووضع القراءة) ----------
    suspend fun capture(page: Int, mode: Int, dim: Float, strokes: List<Stroke>, notes: List<NoteItem>, title: String): Boolean {
        return try {
            val w = 1500
            val src = render(page, w)
            val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            readerArray(mode)?.let { paint.colorFilter = ColorMatrixColorFilter(ColorMatrix(it)) }
            c.drawBitmap(src, 0f, 0f, paint)
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            }
            val fw = out.width.toFloat()
            val fh = out.height.toFloat()
            strokes.forEach { st ->
                if (st.pts.isEmpty()) return@forEach
                sp.color = st.color
                sp.alpha = (st.alpha * 255).toInt()
                sp.strokeWidth = st.width * fw
                val path = Path()
                path.moveTo(st.pts[0].first * fw, st.pts[0].second * fh)
                if (st.pts.size == 1) path.lineTo(st.pts[0].first * fw + 0.1f, st.pts[0].second * fh)
                st.pts.drop(1).forEach { path.lineTo(it.first * fw, it.second * fh) }
                c.drawPath(path, sp)
            }
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; textSize = fw * 0.028f }
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFE680.toInt() }
            notes.forEach { n ->
                val tw = (fw * 0.4f).toInt()
                val sl = StaticLayout.Builder.obtain(n.text, 0, n.text.length, tp, tw)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
                val x = (n.x * fw).coerceAtMost(fw - tw - 20f)
                val y = n.y * fh
                c.drawRoundRect(RectF(x, y, x + tw + 20f, y + sl.height + 20f), 16f, 16f, bg)
                c.save(); c.translate(x + 10f, y + 10f); sl.draw(c); c.restore()
            }
            if (dim > 0f) c.drawColor((dim * 255).toInt() shl 24)
            savePng(out, "${title.take(40).replace(Regex("[^\\p{L}\\p{N} _-]"), "")}_p${page + 1}")
        } catch (e: Exception) {
            false
        }
    }

    private suspend fun savePng(b: Bitmap, name: String): Boolean = withContext(Dispatchers.IO) {
        val fname = "${name.trim().ifEmpty { "page" }}_${System.currentTimeMillis() / 1000}.png"
        if (Build.VERSION.SDK_INT >= 29) {
            val cv = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fname)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/BookFinder")
            }
            val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return@withContext false
            ctx.contentResolver.openOutputStream(uri)?.use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: return@withContext false
            true
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "BookFinder").apply { mkdirs() }
            val f = File(dir, fname)
            f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            MediaScannerConnection.scanFile(ctx, arrayOf(f.absolutePath), null, null)
            true
        }
    }

    companion object {
        /** مصفوفة ألوان وضع القراءة: 1 ليلي (عكس الألوان)، 2 ورقي دافئ */
        fun readerArray(mode: Int): FloatArray? = when (mode) {
            1 -> floatArrayOf(
                -0.9f, 0f, 0f, 0f, 235f,
                0f, -0.9f, 0f, 0f, 235f,
                0f, 0f, -0.9f, 0f, 235f,
                0f, 0f, 0f, 1f, 0f,
            )
            2 -> floatArrayOf(
                0.96f, 0f, 0f, 0f, 0f,
                0f, 0.90f, 0f, 0f, 0f,
                0f, 0f, 0.74f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )
            else -> null
        }

        fun dir(ctx: Context) = File(ctx.filesDir, "books").apply { mkdirs() }

        fun cacheSize(ctx: Context): Long = dir(ctx).listFiles()?.sumOf { it.length() } ?: 0L

        fun clearCache(ctx: Context) {
            dir(ctx).listFiles()?.forEach { it.delete() }
        }

        /**
         * يفتح الكتاب: يستخدم النسخة المخزنة إن وُجدت وإلا ينزّلها إلى ذاكرة التطبيق
         * (ليست مجلد التنزيلات) مع إبلاغ التقدّم.
         */
        suspend fun open(ctx: Context, url: String, onProgress: (Int) -> Unit): PdfBook {
            val id = Prefs.idOf(url)
            val f = File(dir(ctx), "$id.pdf")
            if (!(f.exists() && f.length() > 1024 && isPdf(f))) {
                withContext(Dispatchers.IO) { download(url, f, onProgress) }
                if (!isPdf(f)) { f.delete(); throw IllegalStateException("not pdf") }
            }
            val b = PdfBook(f, id, ctx.applicationContext)
            b.computeRatios()
            return b
        }

        private fun isPdf(f: File): Boolean = try {
            f.inputStream().use { val h = ByteArray(1024); val n = it.read(h); String(h, 0, maxOf(n, 0), Charsets.ISO_8859_1).contains("%PDF") }
        } catch (e: Exception) { false }

        private fun download(url: String, dest: File, onProgress: (Int) -> Unit) {
            var u = url
            var tries = 0
            while (true) {
                val c = URL(u).openConnection() as HttpURLConnection
                c.connectTimeout = 15000
                c.readTimeout = 30000
                c.instanceFollowRedirects = false
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
                try {
                    val code = c.responseCode
                    if (code in 300..399 && tries < 6) {
                        val loc = c.getHeaderField("Location") ?: throw IllegalStateException("redirect")
                        u = URL(URL(u), loc).toString()
                        tries++
                        continue
                    }
                    if (code != 200) throw IllegalStateException("http $code")
                    val total = c.contentLengthLong
                    val tmp = File(dest.parentFile, dest.name + ".part")
                    var done = 0L
                    c.inputStream.use { ins ->
                        tmp.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = ins.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n
                                if (total > 0) onProgress((done * 100 / total).toInt())
                            }
                        }
                    }
                    tmp.renameTo(dest)
                    return
                } finally {
                    c.disconnect()
                }
            }
        }
    }
}
