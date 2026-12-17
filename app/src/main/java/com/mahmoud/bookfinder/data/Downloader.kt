package com.mahmoud.bookfinder.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.widget.Toast

/** تحميل الملف إلى مجلد التنزيلات عبر مدير التنزيل في النظام (يعرض إشعار تقدّم وإتمام) */
object Downloader {
    private fun safeName(title: String, ext: String): String {
        val base = title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ")
            .replace(Regex("\\s+"), " ").trim().take(80).ifEmpty { "book" }
        return "$base.$ext"
    }

    fun enqueue(context: Context, url: String, title: String, label: String) {
        val name = safeName(title, label.lowercase())
        try {
            val req = DownloadManager.Request(Uri.parse(url))
                .setTitle(name)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
            (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
            Toast.makeText(context, "بدأ التحميل: $name", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "تعذّر بدء التحميل", Toast.LENGTH_SHORT).show()
        }
    }
}
