package com.mahmoud.bookfinder.data

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import java.io.IOException
import kotlin.coroutines.resume

/** متصفح مخفي (WebView) يحمّل الصفحة كمتصفح حقيقي بجافاسكربت ويعيد HTML الناتج */
object WebFetcher {
    @SuppressLint("StaticFieldLeak")
    private var app: Context? = null

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    fun init(c: Context) { app = c.applicationContext }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun html(url: String, waitMs: Long = 1500, timeoutMs: Long = 20_000, desktop: Boolean = false): String =
        run(url, "document.documentElement.outerHTML", waitMs, timeoutMs, desktop)

    /** يحمّل الصفحة وينفّذ js ويعيد ناتجه نصاً */
    /** اثنان كحد أقصى معاً: تعدد المتصفحات المخفية يستهلك الذاكرة فيُغلق التطبيق */
    private val gate = kotlinx.coroutines.sync.Semaphore(2)

    suspend fun run(url: String, js: String, waitMs: Long = 1500, timeoutMs: Long = 20_000, desktop: Boolean = false): String {
        gate.acquire()
        try { return runOne(url, js, waitMs, timeoutMs, desktop) } finally { gate.release() }
    }

    private suspend fun runOne(url: String, js: String, waitMs: Long, timeoutMs: Long, desktop: Boolean): String {
        val r = withTimeoutOrNull(timeoutMs) {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine<String?> { cont ->
                    val ctx = app
                    if (ctx == null) { cont.resume(null); return@suspendCancellableCoroutine }
                    val wv = WebView(ctx)
                    var done = false
                    fun finish(res: String?) {
                        if (done) return
                        done = true
                        runCatching { wv.stopLoading(); wv.destroy() }
                        if (cont.isActive) cont.resume(res)
                    }
                    wv.settings.javaScriptEnabled = true
                    wv.settings.domStorageEnabled = true
                    wv.settings.blockNetworkImage = true
                    wv.settings.userAgentString = if (desktop)
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
                    else
                        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                    wv.webViewClient = object : WebViewClient() {
                        override fun onPageFinished(v: WebView, u: String?) {
                            // Handler وليس v.postDelayed: الـ WebView غير مرتبط بنافذة فلا تُنفَّذ مهام post عليه
                            handler.postDelayed({
                                if (done) return@postDelayed
                                v.evaluateJavascript(js) { s ->
                                    finish(runCatching { JSONArray("[$s]").getString(0) }.getOrNull())
                                }
                            }, waitMs)
                        }
                        override fun onReceivedError(v: WebView, req: WebResourceRequest, err: WebResourceError) {
                            if (req.isForMainFrame) finish(null)
                        }
                    }
                    cont.invokeOnCancellation { handler.post { if (!done) { done = true; runCatching { wv.destroy() } } } }
                    wv.loadUrl(url)
                }
            }
        }
        return r ?: throw IOException("تعذر تحميل الصفحة عبر المتصفح")
    }
}
