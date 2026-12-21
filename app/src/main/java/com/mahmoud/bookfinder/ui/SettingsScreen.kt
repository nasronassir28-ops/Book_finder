package com.mahmoud.bookfinder.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mahmoud.bookfinder.BuildConfig
import com.mahmoud.bookfinder.data.PdfBook
import com.mahmoud.bookfinder.data.Prefs
import com.mahmoud.bookfinder.update.Updater
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler { onClose() }
    var size by remember { mutableLongStateOf(PdfBook.cacheSize(ctx)) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
                Text(tr("الإعدادات", "Settings", "Réglages"), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SettingsCard(tr("المظهر", "Appearance", "Apparence")) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            0 to tr("حسب النظام", "System", "Système"),
                            1 to tr("فاتح", "Light", "Clair"),
                            2 to tr("داكن", "Dark", "Sombre"),
                        ).forEach { (v, label) ->
                            FilterChip(selected = Prefs.theme == v, onClick = { Prefs.updateTheme(v) }, label = { Text(label) })
                        }
                    }
                }
                SettingsCard(tr("لغة التطبيق", "App language", "Langue de l'application")) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ar" to "العربية", "en" to "English", "fr" to "Français").forEach { (v, label) ->
                            FilterChip(selected = Prefs.lang == v, onClick = { Prefs.updateLang(v) }, label = { Text(label) })
                        }
                    }
                }
                SettingsCard(tr("القراءة", "Reading", "Lecture")) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            0 to tr("عادي", "Normal", "Normal"),
                            1 to tr("ليلي", "Night", "Nuit"),
                            2 to tr("ورقي", "Sepia", "Sépia"),
                        ).forEach { (v, label) ->
                            FilterChip(selected = Prefs.readerMode == v, onClick = { Prefs.updateReaderMode(v) }, label = { Text(label) })
                        }
                    }
                    Text(
                        tr("وضع القراءة الافتراضي داخل القارئ، ويمكن تغييره أثناء القراءة.",
                            "Default reading mode in the reader; you can change it while reading.",
                            "Mode de lecture par défaut ; modifiable pendant la lecture."),
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
                    )
                }
                SettingsCard(tr("التخزين", "Storage", "Stockage")) {
                    Text(
                        tr("الكتب المفتوحة للقراءة (دون تحميلها): ", "Books opened for reading (not downloaded): ", "Livres ouverts en lecture (non téléchargés) : ") +
                            "%.1f MB".format(size / 1048576.0),
                        fontSize = 14.sp,
                    )
                    FilledTonalButton(
                        onClick = {
                            PdfBook.clearCache(ctx); size = PdfBook.cacheSize(ctx)
                            Toast.makeText(ctx, tr("تم المسح", "Cleared", "Effacé"), Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.padding(top = 8.dp),
                    ) { Text(tr("مسح الكتب المخزنة", "Clear stored books", "Effacer les livres stockés")) }
                }
                SettingsCard(tr("حول التطبيق", "About", "À propos")) {
                    Text(tr("باحث الكتب الحرة", "Free Book Finder", "Chercheur de livres libres"), fontWeight = FontWeight.SemiBold)
                    Text(tr("الإصدار ", "Version ", "Version ") + Updater.currentName(ctx), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (BuildConfig.FULL) FilledTonalButton(
                        enabled = !Updater.checking,
                        onClick = {
                            scope.launch {
                                val found = Updater.manualCheck(ctx)
                                if (!found) Toast.makeText(ctx, tr("أنت على آخر إصدار", "You're up to date", "Vous êtes à jour"), Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.padding(top = 8.dp),
                    ) { Text(if (Updater.checking) tr("جارٍ الفحص…", "Checking…", "Vérification…") else tr("تحقق من التحديث", "Check for updates", "Rechercher une mise à jour")) }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp, shadowElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 6.dp))
            content()
        }
    }
}
