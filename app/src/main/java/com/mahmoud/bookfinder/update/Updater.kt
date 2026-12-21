package com.mahmoud.bookfinder.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val code: Int, val name: String, val url: String, val notes: String)

/**
 * تحديث من داخل التطبيق: يقرأ آخر Release في المستودع العام للـ APK
 * (رقم البناء في وصف الإصدار build=N) ويقارنه برقم إصدار التطبيق الحالي.
 */
object Updater {
    private const val API = "https://api.github.com/repos/nasronassir28-ops/Book_finder/releases/tags/latest"

    /** يلاحظه الواجهة: تحديث متاح لم يُرفض بعد */
    var available by mutableStateOf<UpdateInfo?>(null)
    var checking by mutableStateOf(false)
    var progress by mutableStateOf<Int?>(null)
    private var checkedOnce = false

    fun currentCode(ctx: Context): Int = try {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else @Suppress("DEPRECATION") pi.versionCode
    } catch (e: Exception) {
        0
    }

    fun currentName(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
    } catch (e: Exception) {
        ""
    }

    /** يعيد التحديث إن وجد وإلا null. أخطاء الشبكة تُعدّ «لا تحديث» */
    private suspend fun fetch(ctx: Context): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val c = URL(API).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 8000
                c.readTimeout = 8000
                c.setRequestProperty("Accept", "application/vnd.github+json")
                if (c.responseCode != 200) return@withContext null
                val j = JSONObject(c.inputStream.bufferedReader().readText())
                val body = j.optString("body")
                val code = Regex("build=(\\d+)").find(body)?.groupValues?.get(1)?.toIntOrNull() ?: return@withContext null
                if (code <= currentCode(ctx)) return@withContext null
                val assets = j.optJSONArray("assets") ?: return@withContext null
                var url: String? = null
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name") == "BookFinder.apk") {
                        url = a.optString("browser_download_url")
                        break
                    }
                }
                if (url.isNullOrEmpty()) return@withContext null
                UpdateInfo(code, j.optString("name"), url, body.replace(Regex("build=\\d+"), "").trim())
            } finally {
                c.disconnect()
            }
        } catch (e: Exception) {
            null
        }
    }

    /** فحص عند فتح التطبيق (مرة واحدة لكل تشغيل) */
    suspend fun autoCheck(ctx: Context) {
        if (checkedOnce) return
        checkedOnce = true
        available = fetch(ctx)
    }

    /** فحص يدوي من الإعدادات. يعيد true إن وُجد تحديث */
    suspend fun manualCheck(ctx: Context): Boolean {
        checking = true
        try {
            val i = fetch(ctx)
            available = i
            return i != null
        } finally {
            checking = false
        }
    }

    fun dismiss() {
        available = null
    }

    /** يحمّل الـ APK إلى الذاكرة المؤقتة ثم يفتح شاشة التثبيت */
    suspend fun downloadAndInstall(ctx: Context, info: UpdateInfo): String? {
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            try {
                ctx.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (e: Exception) {
            }
            return "اسمح للتطبيق بتثبيت التحديثات من الشاشة التي فُتحت، ثم عُد واضغط تحديث"
        }
        progress = 0
        try {
            val file = withContext(Dispatchers.IO) {
                val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val f = File(dir, "BookFinder-${info.code}.apk")
                val c = URL(info.url).openConnection() as HttpURLConnection
                try {
                    c.connectTimeout = 15000
                    c.readTimeout = 30000
                    c.instanceFollowRedirects = true
                    if (c.responseCode != 200) throw Exception("http " + c.responseCode)
                    val total = c.contentLengthLong
                    var done = 0L
                    c.inputStream.use { ins ->
                        f.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = ins.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n
                                if (total > 0) progress = (done * 100 / total).toInt()
                            }
                        }
                    }
                } finally {
                    c.disconnect()
                }
                f
            }
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return null
        } catch (e: Exception) {
            return "تعذّر تنزيل التحديث. تحقق من الاتصال وأعد المحاولة"
        } finally {
            progress = null
        }
    }
}
