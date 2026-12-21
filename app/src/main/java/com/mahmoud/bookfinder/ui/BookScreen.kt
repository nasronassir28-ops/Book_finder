package com.mahmoud.bookfinder.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.mahmoud.bookfinder.data.Prefs
import coil.compose.AsyncImage
import com.mahmoud.bookfinder.data.Book
import com.mahmoud.bookfinder.data.DownloadLink
import com.mahmoud.bookfinder.data.Downloader
import com.mahmoud.bookfinder.data.FilesState
import kotlinx.coroutines.launch
import com.mahmoud.bookfinder.data.Lang
import com.mahmoud.bookfinder.data.Source

private fun openInBrowser(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookScreen(vm: SearchViewModel, onSettings: () -> Unit, onRead: (String, String) -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val brass = brass()

    fun go() { focus.clearFocus(); vm.search() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
            item {
                val p = MaterialTheme.colorScheme.primary
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                        .background(Brush.linearGradient(listOf(p, Color(0xFF6A4BD8))))
                        .statusBarsPadding().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 22.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            tr("باحث الكتب الحرة", "Free Book Finder", "Chercheur de livres libres"),
                            fontWeight = FontWeight.ExtraBold, fontSize = 27.sp, color = Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onSettings) {
                            Icon(Icons.Filled.Settings, tr("الإعدادات", "Settings", "Réglages"), tint = Color.White)
                        }
                    }
                    Text(
                        tr("ابحث عن كتاب واحصل على روابط تحميل مباشرة، أو اقرأه فوراً.",
                            "Find a book and get direct download links, or read it right away.",
                            "Trouvez un livre, téléchargez-le ou lisez-le tout de suite."),
                        color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp,
                        modifier = Modifier.padding(top = 2.dp, bottom = 16.dp, end = 8.dp),
                    )
                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = Color.White,
                    )
                    Row(Modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = vm.query,
                            onValueChange = { vm.query = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text(tr("اسم الكتاب أو المؤلف", "Book title or author", "Titre ou auteur")) },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { go() }),
                        )
                        if (vm.loading) FilledTonalButton(
                            onClick = { vm.cancelSearch() },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.height(56.dp),
                        ) { Text(tr("إلغاء", "Cancel", "Annuler"), fontWeight = FontWeight.Bold) }
                        else FilledTonalButton(
                            onClick = ::go,
                            enabled = vm.query.isNotBlank() || vm.author.isNotBlank(),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.height(56.dp),
                            colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(containerColor = Color.White, contentColor = p),
                        ) { Text(tr("بحث", "Search", "Chercher"), fontWeight = FontWeight.Bold) }
                    }
                    OutlinedTextField(
                        value = vm.author,
                        onValueChange = { vm.author = it },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 8.dp),
                        placeholder = { Text(tr("اسم المؤلف (اختياري)", "Author (optional)", "Auteur (facultatif)")) },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { go() }),
                    )
                }
            }
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    if (Prefs.lastUrl.isNotEmpty()) Surface(
                        onClick = { onRead(Prefs.lastUrl, Prefs.lastTitle) },
                        shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.PlayArrow, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(tr("تابع القراءة", "Continue reading", "Reprendre la lecture"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
                                Text(Prefs.lastTitle.ifEmpty { "—" }, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }
                    FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Lang.entries.forEach { l ->
                            FilterChip(selected = vm.lang == l, onClick = { vm.lang = l }, label = { Text(l.title()) }, shape = RoundedCornerShape(12.dp))
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Source.available.forEach { s ->
                            FilterChip(selected = s in vm.sources, onClick = { vm.toggleSource(s) }, label = { Text(s.title()) }, shape = RoundedCornerShape(12.dp))
                        }
                    }
                    if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(4.dp)))
                    vm.crashNote?.let {
                        Text(
                            tr("تنبيه: أُغلق التطبيق سابقاً بسبب: ", "Notice: the app closed earlier because: ", "Info : l'application s'est fermée à cause de : ") + it,
                            color = MaterialTheme.colorScheme.error, fontSize = 12.sp,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                    vm.status?.let {
                        Text(
                            it.text,
                            color = if (it.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                        )
                    }
                }
            }

            vm.sections.forEach { sec ->
                item(key = "h_${sec.source.name}") {
                    Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(sec.source.title(), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                        Spacer(Modifier.width(10.dp))
                        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(
                                "${sec.books.size}", fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                items(sec.books, key = { it.key }) { book ->
                    Surface(
                        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp, shadowElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    ) {
                        BookRow(
                            book = book,
                            filesState = (book.archiveId ?: book.resolveUrl)?.let { vm.files[it] },
                            onNeedFiles = { (book.archiveId ?: book.resolveUrl)?.let(vm::loadFiles) },
                            onRetry = { (book.archiveId ?: book.resolveUrl)?.let(vm::loadFiles) },
                            onDownload = { l -> if (l.page) openInBrowser(context, l.url) else Downloader.enqueue(context, l.url, book.title, l.label) },
                            onRead = { l -> onRead(l.url, book.title) },
                        )
                    }
                }
            }

            item {
                Text(
                    tr("تعرض النتائج كتباً في الملكية العامة أو المتاحة للتحميل الحر. تأكد من شروط الاستخدام في صفحة كل كتاب.",
                        "Results show public-domain or freely downloadable books. Check the terms of use on each book's page.",
                        "Les résultats montrent des livres du domaine public ou librement téléchargeables. Vérifiez les conditions d'utilisation."),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp),
                )
            }
        }
    }
}

private fun isPdfLink(l: DownloadLink): Boolean =
    l.label.contains("pdf", ignoreCase = true) || l.url.substringBefore('?').endsWith(".pdf", ignoreCase = true)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookRow(
    book: Book,
    filesState: FilesState?,
    onNeedFiles: () -> Unit,
    onRetry: () -> Unit,
    onDownload: (DownloadLink) -> Unit,
    onRead: (DownloadLink) -> Unit,
) {
    val fid = book.archiveId ?: book.resolveUrl
    if (fid != null) LaunchedEffect(fid) { onNeedFiles() }

    Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Cover(book)
        Column(Modifier.weight(1f)) {
            Text(
                book.title.ifEmpty { tr("بدون عنوان", "Untitled", "Sans titre") },
                fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 24.sp,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            if (book.author.isNotEmpty()) Text(
                book.author, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            Spacer(Modifier.height(10.dp))

            if (fid == null) {
                LinkButtons(book.links, onDownload, onRead, withSize = false)
            } else when (filesState) {
                null, FilesState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("جارٍ جلب روابط التحميل المباشرة...", "Fetching direct links…", "Recherche des liens directs…"), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilesState.Failed -> FilledTonalButton(onClick = onRetry) { Text(tr("تعذر الجلب. أعد المحاولة", "Failed. Retry", "Échec. Réessayer")) }
                is FilesState.Ready -> if (filesState.links.isEmpty()) {
                    Text(
                        tr("لا يوجد ملف تحميل مباشر لهذا الكتاب.", "No direct file for this book.", "Aucun fichier direct pour ce livre."), fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LinkButtons(filesState.links, onDownload, onRead, withSize = true)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkButtons(links: List<DownloadLink>, onDownload: (DownloadLink) -> Unit, onRead: (DownloadLink) -> Unit, withSize: Boolean) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        links.filter { !it.page }.forEach { l ->
            if (isPdfLink(l)) Button(
                onClick = { onRead(l) }, shape = RoundedCornerShape(12.dp),
                modifier = Modifier.heightIn(min = 38.dp),
            ) { Text(tr("قراءة", "Read", "Lire"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
            val text = tr("تحميل ", "Download ", "Télécharger ") + l.label + if (withSize && l.size.isNotEmpty()) " ${l.size}" else ""
            FilledTonalButton(
                onClick = { onDownload(l) }, shape = RoundedCornerShape(12.dp),
                modifier = Modifier.heightIn(min = 38.dp),
            ) { Text(text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
        }
    }
}

@Composable
private fun Cover(book: Book) {
    Box(
        Modifier.size(width = 72.dp, height = 104.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (book.cover == null) {
            Text(
                book.title.trim().take(1).ifEmpty { "؟" },
                fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = brass(),
            )
        } else {
            AsyncImage(
                model = book.cover, contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
