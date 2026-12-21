package com.mahmoud.bookfinder

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import com.mahmoud.bookfinder.ui.BookScreen
import com.mahmoud.bookfinder.ui.BookTheme
import com.mahmoud.bookfinder.ui.SearchViewModel

class MainActivity : ComponentActivity() {
    private val vm: SearchViewModel by viewModels()

    private val storagePermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.mahmoud.bookfinder.data.WebFetcher.init(this)
        com.mahmoud.bookfinder.data.Store.init(this)

        // نسجّل سبب أي إغلاق مفاجئ ونعرضه في المرة التالية لنعرف السبب
        val crashFile = java.io.File(filesDir, "crash.txt")
        runCatching {
            if (crashFile.exists()) {
                vm.crashNote = crashFile.readText().lineSequence().firstOrNull { it.isNotBlank() }?.take(200)
                crashFile.delete()
            }
        }
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { crashFile.writeText(e.toString() + "\n" + e.stackTraceToString().take(1500)) }
            prev?.uncaughtException(t, e)
        }

        // أندرويد 9 وما دون يحتاج إذن الكتابة للتحميل إلى مجلد التنزيلات
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }

        setContent {
            BookTheme {
                BookScreen(vm)
                com.mahmoud.bookfinder.ui.UpdateHost()
            }
        }
    }
}
