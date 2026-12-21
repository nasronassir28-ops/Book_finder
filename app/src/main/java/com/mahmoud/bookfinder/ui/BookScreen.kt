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
import androidx.compose.material3.TextButton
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
fun BookScreen(vm: SearchViewModel) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val brass = brass()

    fun go() { focus.clearFocus(); vm.search() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 20.dp),
        ) {
            item {
                Text(
                    "باحث الكتب الحرة",
                    fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 32.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    "ابحث عن كتاب واحصل على روابط تحميل مباشرة من مصادر قانونية مجانية.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp, bottom = 16.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = vm.query,
                        onValueChange = { vm.query = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("اسم الكتاب أو المؤلف") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { go() }),
                    )
                    if (vm.loading) FilledTonalButton(
                        onClick = { vm.cancelSearch() },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(56.dp),
                    ) { Text("إلغاء", fontWeight = FontWeight.Bold) }
                    else Button(
                        onClick = ::go,
                        enabled = vm.query.isNotBlank() || vm.author.isNotBlank(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(56.dp),
                    ) { Text("بحث", fontWeight = FontWeight.Bold) }
                }
                OutlinedTextField(
                    value = vm.author,
                    onValueChange = { vm.author = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    placeholder = { Text("اسم المؤلف (اختياري، يرفع دقة البحث)") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { go() }),
                )
                FlowRow(
                    Modifier.padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Lang.entries.forEach { l ->
                        FilterChip(selected = vm.lang == l, onClick = { vm.lang = l }, label = { Text(l.label) })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Source.available.forEach { s ->
                        FilterChip(selected = s in vm.sources, onClick = { vm.toggleSource(s) }, label = { Text(s.label) })
                    }
                }
                if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 14.dp))
                vm.crashNote?.let {
                    Text(
                        "تنبيه: أُغلق التطبيق سابقاً بسبب: $it",
                        color = MaterialTheme.colorScheme.error, fontSize = 12.sp,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
                vm.status?.let {
                    Text(
                        it.text,
                        color = if (it.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 18.dp, bottom = 4.dp),
                    )
                }
            }

            vm.sections.forEach { sec ->
                item(key = "h_${sec.source.name}") {
                    Column(Modifier.padding(top = 24.dp)) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                sec.source.label,
                                fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "${sec.books.size} نتيجة", fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        HorizontalDivider(thickness = 2.dp, color = brass)
                    }
                }
                items(sec.books, key = { it.key }) { book ->
                    BookRow(
                        book = book,
                        filesState = (book.archiveId ?: book.resolveUrl)?.let { vm.files[it] },
                        onNeedFiles = { (book.archiveId ?: book.resolveUrl)?.let(vm::loadFiles) },
                        onRetry = { (book.archiveId ?: book.resolveUrl)?.let(vm::loadFiles) },
                        onDownload = { l -> if (l.page) openInBrowser(context, l.url) else Downloader.enqueue(context, l.url, book.title, l.label) },
                        onOpenPage = { openInBrowser(context, book.resolveUrl ?: "https://archive.org/details/${Uri.encode(book.archiveId.orEmpty())}") },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }
            }

            item {
                Text(
                    "تعرض النتائج كتباً في الملكية العامة أو المتاحة للتحميل الحر فقط. " +
                        "تأكد من شروط الاستخدام في صفحة كل كتاب.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 32.dp),
                )
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                if (com.mahmoud.bookfinder.BuildConfig.FULL) TextButton(
                    enabled = !com.mahmoud.bookfinder.update.Updater.checking,
                    onClick = {
                        scope.launch {
                            val found = com.mahmoud.bookfinder.update.Updater.manualCheck(context)
                            if (!found) android.widget.Toast.makeText(context, "أنت على آخر إصدار", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Text(
                        if (com.mahmoud.bookfinder.update.Updater.checking) "جارٍ الفحص…"
                        else "الإصدار ${com.mahmoud.bookfinder.update.Updater.currentName(context)} — تحقق من التحديث",
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookRow(
    book: Book,
    filesState: FilesState?,
    onNeedFiles: () -> Unit,
    onRetry: () -> Unit,
    onDownload: (DownloadLink) -> Unit,
    onOpenPage: () -> Unit,
) {
    val fid = book.archiveId ?: book.resolveUrl
    if (fid != null) LaunchedEffect(fid) { onNeedFiles() }

    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Cover(book)
        Column(Modifier.weight(1f)) {
            Text(
                book.title.ifEmpty { "بدون عنوان" },
                fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 26.sp,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            if (book.author.isNotEmpty()) Text(
                book.author, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            Spacer(Modifier.height(10.dp))

            if (fid == null) {
                LinkButtons(book.links, onDownload, withSize = false)
            } else when (filesState) {
                null, FilesState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("جارٍ جلب روابط التحميل المباشرة...", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilesState.Failed -> FilledTonalButton(onClick = onRetry) { Text("تعذر الجلب. أعد المحاولة") }
                is FilesState.Ready -> if (filesState.links.isEmpty()) {
                    Text(
                        "لا يوجد ملف تحميل مباشر لهذا الكتاب.", fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LinkButtons(filesState.links, onDownload, withSize = true)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkButtons(links: List<DownloadLink>, onDownload: (DownloadLink) -> Unit, withSize: Boolean) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        links.filter { !it.page }.forEach { l ->
            val text = if (l.page) l.label else if (withSize) "تحميل ${l.label}" + if (l.size.isNotEmpty()) " ${l.size}" else "" else l.label
            if (l.main) Button(
                onClick = { onDownload(l) }, shape = RoundedCornerShape(8.dp),
                modifier = Modifier.heightIn(min = 38.dp),
            ) { Text(text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
            else FilledTonalButton(
                onClick = { onDownload(l) }, shape = RoundedCornerShape(8.dp),
                modifier = Modifier.heightIn(min = 38.dp),
            ) { Text(text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
        }
    }
}

@Composable
private fun Cover(book: Book) {
    Box(
        Modifier.size(width = 64.dp, height = 92.dp)
            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 4.dp, bottomStart = 8.dp, bottomEnd = 4.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (book.cover == null) {
            Text(
                book.title.trim().take(1).ifEmpty { "؟" },
                fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = brass(),
            )
        } else {
            AsyncImage(
                model = book.cover, contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
