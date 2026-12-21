package com.mahmoud.bookfinder.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.mahmoud.bookfinder.update.Updater
import kotlinx.coroutines.launch

/** نافذة «يتوفر تحديث» + الفحص التلقائي عند فتح التطبيق */
@Composable
fun UpdateHost() {
    if (!com.mahmoud.bookfinder.BuildConfig.FULL) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { Updater.autoCheck(ctx) }
    val info = Updater.available ?: return
    val busy = Updater.progress != null
    AlertDialog(
        onDismissRequest = { if (!busy) Updater.dismiss() },
        title = { Text("يتوفر تحديث جديد") },
        text = {
            Column {
                Text(if (info.notes.isNotBlank()) info.notes.take(400) else info.name)
                val p = Updater.progress
                if (p != null) {
                    LinearProgressIndicator(progress = { p / 100f }, modifier = Modifier.fillMaxWidth())
                    Text("جارٍ التنزيل $p%")
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                scope.launch {
                    val err = Updater.downloadAndInstall(ctx, info)
                    if (err != null) Toast.makeText(ctx, err, Toast.LENGTH_LONG).show()
                }
            }) { Text("تحديث") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { Updater.dismiss() }) { Text("لاحقاً") } },
    )
}
