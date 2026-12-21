package com.mahmoud.bookfinder

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.mahmoud.bookfinder.ui.ReaderScreen
import com.mahmoud.bookfinder.ui.SettingsScreen
import com.mahmoud.bookfinder.ui.UpdateHost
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
        com.mahmoud.bookfinder.data.Prefs.init(this)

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

        enableEdgeToEdge()
        setContent {
            BookTheme {
                var settings by rememberSaveable { mutableStateOf(false) }
                var readUrl by rememberSaveable { mutableStateOf("") }
                var readTitle by rememberSaveable { mutableStateOf("") }
                Box(Modifier.fillMaxSize()) {
                    BookScreen(vm, onSettings = { settings = true }, onRead = { u, t -> readUrl = u; readTitle = t })
                    if (settings) SettingsScreen { settings = false }
                    if (readUrl.isNotEmpty()) ReaderScreen(readUrl, readTitle) { readUrl = "" }
                    UpdateHost()
                }
            }
        }
    }
}
