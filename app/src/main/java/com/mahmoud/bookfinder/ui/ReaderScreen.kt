package com.mahmoud.bookfinder.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mahmoud.bookfinder.data.NoteItem
import com.mahmoud.bookfinder.data.PdfBook
import com.mahmoud.bookfinder.data.Prefs
import com.mahmoud.bookfinder.data.Stroke
import kotlinx.coroutines.launch

private enum class Tool { NONE, PEN, HL, NOTE, ERASE }

private val Palette = listOf(0xFFFFEB3B, 0xFFE53935, 0xFF1E88E5, 0xFF43A047, 0xFFF06292, 0xFF111111).map { it.toInt() }

private data class NoteEdit(val page: Int, val idx: Int, val x: Float, val y: Float, val text: String)

@Composable
fun ReaderScreen(url: String, title: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val id = remember(url) { Prefs.idOf(url) }

    var book by remember { mutableStateOf<PdfBook?>(null) }
    var progress by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }

    LaunchedEffect(url, attempt) {
        error = false; progress = 0
        try {
            book = PdfBook.open(ctx, url) { progress = it }
            Prefs.setLast(title, url)
        } catch (e: Exception) {
            error = true
        }
    }
    DisposableEffect(url) { onDispose { book?.close() } }
    BackHandler { onClose() }

    val mode = Prefs.readerMode
    val bg = when (mode) {
        1 -> Color(0xFF0A0A0A)
        2 -> Color(0xFFD9CDB2)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Surface(Modifier.fillMaxSize(), color = bg) {
        val b = book
        if (b == null) {
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                if (error) {
                    Text(
                        tr("تعذّر فتح الكتاب. قد لا يكون الرابط ملف PDF صالحاً أو أن الاتصال ضعيف.",
                            "Couldn't open the book. The link may not be a valid PDF, or the connection is weak.",
                            "Impossible d'ouvrir le livre. Le lien n'est peut-être pas un PDF valide, ou la connexion est faible."),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.size(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { attempt++ }) { Text(tr("أعد المحاولة", "Retry", "Réessayer")) }
                        TextButton(onClick = onClose) { Text(tr("رجوع", "Back", "Retour")) }
                    }
                } else {
                    Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.size(12.dp))
                    if (progress > 0) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(
                        if (progress > 0) tr("جارٍ التحميل $progress%", "Loading $progress%", "Chargement $progress %")
                        else tr("جارٍ التحضير…", "Preparing…", "Préparation…"),
                        modifier = Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onClose) { Text(tr("إلغاء", "Cancel", "Annuler")) }
                }
            }
            return@Surface
        }
        ReaderContent(b, id, title, onClose)
    }
}

@Composable
private fun ReaderContent(book: PdfBook, id: String, title: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState(initialFirstVisibleItemIndex = Prefs.page(id).coerceIn(0, (book.pageCount - 1).coerceAtLeast(0)))

    var strokes by remember { mutableStateOf<Map<Int, List<Stroke>>>(emptyMap()) }
    var notes by remember { mutableStateOf<Map<Int, List<NoteItem>>>(emptyMap()) }
    LaunchedEffect(book) {
        val (s, n) = book.loadAnn()
        strokes = s; notes = n
    }
    fun persist() { scope.launch { book.saveAnn(strokes, notes) } }

    LaunchedEffect(list) {
        snapshotFlow { list.firstVisibleItemIndex }.collect { Prefs.setPage(id, it) }
    }

    var tool by remember { mutableStateOf(Tool.NONE) }
    var penIdx by remember { mutableStateOf(1) }
    var hlIdx by remember { mutableStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var jump by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<NoteEdit?>(null) }
    val undo = remember { mutableStateListOf<Int>() }

    val mode = Prefs.readerMode
    val filter = remember(mode) { PdfBook.readerArray(mode)?.let { ColorFilter.colorMatrix(ColorMatrix(it)) } }
    val onBar = if (mode == 1) Color(0xFFE6E6E6) else MaterialTheme.colorScheme.onSurface
    val barBg = if (mode == 1) Color(0xFF1A1A1A) else MaterialTheme.colorScheme.surface

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // الشريط العلوي
            Surface(color = barBg, shadowElevation = 3.dp) {
                Column(Modifier.statusBarsPadding()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = onBar) }
                        Column(Modifier.weight(1f).clickable { jump = true }) {
                            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = onBar, fontSize = 15.sp)
                            Text(
                                "${list.firstVisibleItemIndex + 1} / ${book.pageCount}",
                                color = onBar.copy(alpha = 0.65f), fontSize = 12.sp,
                            )
                        }
                        IconButton(onClick = {
                            val pg = list.firstVisibleItemIndex
                            scope.launch {
                                val ok = book.capture(pg, Prefs.readerMode, Prefs.dim, strokes[pg].orEmpty(), notes[pg].orEmpty(), title)
                                Toast.makeText(
                                    ctx,
                                    if (ok) tr("حُفظت لقطة الصفحة في المعرض", "Page screenshot saved to gallery", "Capture de la page enregistrée dans la galerie")
                                    else tr("تعذّر حفظ اللقطة", "Couldn't save the screenshot", "Échec de l'enregistrement"),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }) { Icon(Icons.Filled.CameraAlt, tr("لقطة الشاشة", "Screenshot", "Capture"), tint = onBar) }
                        IconButton(onClick = { showSettings = !showSettings }) { Icon(Icons.Filled.Tune, tr("إعدادات القراءة", "Reading settings", "Réglages"), tint = onBar) }
                    }
                    if (showSettings) Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                0 to tr("عادي", "Normal", "Normal"),
                                1 to tr("ليلي", "Night", "Nuit"),
                                2 to tr("ورقي", "Sepia", "Sépia"),
                            ).forEach { (m, label) ->
                                FilterChip(selected = Prefs.readerMode == m, onClick = { Prefs.updateReaderMode(m) }, label = { Text(label) })
                            }
                        }
                        Text(tr("تعتيم الشاشة", "Dimming", "Luminosité"), color = onBar.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                        Slider(value = Prefs.dim, onValueChange = { Prefs.updateDim(it) }, valueRange = 0f..0.6f)
                    }
                }
            }

            // الصفحات
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val density = LocalDensity.current
                val widthPx = with(density) { maxWidth.roundToPx() }.coerceAtLeast(300)
                LazyColumn(
                    state = list,
                    userScrollEnabled = tool == Tool.NONE,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(book.pageCount, key = { it }) { i ->
                        PageView(
                            book = book, index = i, widthPx = widthPx, tool = tool,
                            color = Color(if (tool == Tool.HL) Palette[hlIdx] else Palette[penIdx]),
                            filter = filter,
                            strokes = strokes[i].orEmpty(), notes = notes[i].orEmpty(),
                            onStrokes = { l, added ->
                                strokes = strokes + (i to l)
                                if (added) undo.add(i)
                                persist()
                            },
                            onNote = { idx, x, y ->
                                edit = NoteEdit(i, idx, x, y, if (idx >= 0) notes[i].orEmpty()[idx].text else "")
                            },
                        )
                    }
                }
                if (Prefs.dim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = Prefs.dim)))
            }

            // شريط الأدوات
            Surface(color = barBg, shadowElevation = 6.dp, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) {
                Column(Modifier.navigationBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp)) {
                    if (tool == Tool.PEN || tool == Tool.HL) Row(
                        Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Palette.forEachIndexed { k, c ->
                            val sel = (if (tool == Tool.HL) hlIdx else penIdx) == k
                            Box(
                                Modifier.padding(horizontal = 6.dp).size(if (sel) 30.dp else 24.dp).clip(CircleShape)
                                    .background(Color(c))
                                    .border(BorderStroke(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else Color.Gray), CircleShape)
                                    .clickable { if (tool == Tool.HL) hlIdx = k else penIdx = k },
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        ToolBtn(Icons.Filled.PanTool, tr("تمرير", "Scroll", "Défiler"), tool == Tool.NONE, onBar) { tool = Tool.NONE }
                        ToolBtn(Icons.Filled.Edit, tr("قلم", "Pen", "Stylo"), tool == Tool.PEN, onBar) { tool = Tool.PEN }
                        ToolBtn(Icons.Filled.Highlight, tr("تظليل", "Highlight", "Surligner"), tool == Tool.HL, onBar) { tool = Tool.HL }
                        ToolBtn(Icons.Filled.StickyNote2, tr("ملاحظة", "Note", "Note"), tool == Tool.NOTE, onBar) { tool = Tool.NOTE }
                        ToolBtn(Icons.Filled.AutoFixNormal, tr("ممحاة", "Eraser", "Gomme"), tool == Tool.ERASE, onBar) { tool = Tool.ERASE }
                        ToolBtn(Icons.AutoMirrored.Filled.Undo, tr("تراجع", "Undo", "Annuler"), false, onBar) {
                            if (undo.isNotEmpty()) {
                                val pg = undo.removeAt(undo.size - 1)
                                val cur = strokes[pg].orEmpty()
                                if (cur.isNotEmpty()) { strokes = strokes + (pg to cur.dropLast(1)); persist() }
                            }
                        }
                    }
                }
            }
        }
    }

    edit?.let { e ->
        var text by remember(e) { mutableStateOf(e.text) }
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text(tr("ملاحظة", "Note", "Note")) },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = {
                    val cur = notes[e.page].orEmpty()
                    val t = text.trim()
                    notes = notes + (e.page to when {
                        t.isEmpty() && e.idx >= 0 -> cur.filterIndexed { k, _ -> k != e.idx }
                        t.isEmpty() -> cur
                        e.idx >= 0 -> cur.mapIndexed { k, n -> if (k == e.idx) n.copy(text = t) else n }
                        else -> cur + NoteItem(e.x, e.y, t)
                    })
                    persist(); edit = null
                }) { Text(tr("حفظ", "Save", "Enregistrer")) }
            },
            dismissButton = {
                Row {
                    if (e.idx >= 0) TextButton(onClick = {
                        notes = notes + (e.page to notes[e.page].orEmpty().filterIndexed { k, _ -> k != e.idx })
                        persist(); edit = null
                    }) { Text(tr("حذف", "Delete", "Supprimer")) }
                    TextButton(onClick = { edit = null }) { Text(tr("إلغاء", "Cancel", "Annuler")) }
                }
            },
        )
    }

    if (jump) {
        var num by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { jump = false },
            title = { Text(tr("اذهب إلى صفحة", "Go to page", "Aller à la page")) },
            text = {
                OutlinedTextField(
                    value = num, onValueChange = { num = it.filter(Char::isDigit).take(5) }, singleLine = true,
                    placeholder = { Text("1 – ${book.pageCount}") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val n = num.toIntOrNull()
                    if (n != null) scope.launch { list.scrollToItem((n - 1).coerceIn(0, book.pageCount - 1)) }
                    jump = false
                }) { Text(tr("اذهب", "Go", "Aller")) }
            },
            dismissButton = { TextButton(onClick = { jump = false }) { Text(tr("إلغاء", "Cancel", "Annuler")) } },
        )
    }
}

@Composable
private fun ToolBtn(icon: ImageVector, label: String, selected: Boolean, tint: Color, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(14.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = if (selected) MaterialTheme.colorScheme.primary else tint)
        Text(label, fontSize = 10.sp, color = if (selected) MaterialTheme.colorScheme.primary else tint, maxLines = 1)
    }
}

@Composable
private fun PageView(
    book: PdfBook, index: Int, widthPx: Int, tool: Tool, color: Color, filter: ColorFilter?,
    strokes: List<Stroke>, notes: List<NoteItem>,
    onStrokes: (List<Stroke>, Boolean) -> Unit,
    onNote: (Int, Float, Float) -> Unit,
) {
    val ratio = book.ratios.getOrElse(index) { 1.41f }
    var bmp by remember(book, index, widthPx) { mutableStateOf(book.cached(index, widthPx)?.asImageBitmap()) }
    LaunchedEffect(book, index, widthPx) {
        if (bmp == null) bmp = runCatching { book.render(index, widthPx).asImageBitmap() }.getOrNull()
    }
    var cur by remember { mutableStateOf<List<Offset>>(emptyList()) }
    val isHl = tool == Tool.HL
    val strokesNow by rememberUpdatedState(strokes)
    val onStrokesNow by rememberUpdatedState(onStrokes)

    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f / ratio).background(Color.White)) {
        val b = bmp
        if (b != null) Image(b, null, Modifier.fillMaxSize(), colorFilter = filter)
        else CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp), strokeWidth = 2.dp)

        val mw = maxWidth
        val mh = maxHeight

        Canvas(
            Modifier.fillMaxSize().then(
                when (tool) {
                    Tool.PEN, Tool.HL -> Modifier.pointerInput(tool, color) {
                        detectDragGestures(
                            onDragStart = { cur = listOf(it) },
                            onDrag = { ch, _ -> ch.consume(); cur = cur + ch.position },
                            onDragEnd = {
                                if (cur.size > 1) {
                                    val w = size.width.toFloat(); val h = size.height.toFloat()
                                    val st = Stroke(
                                        color.toArgb(), if (isHl) 0.03f else 0.0045f, if (isHl) 0.4f else 1f,
                                        cur.map { it.x / w to it.y / h },
                                    )
                                    onStrokesNow(strokesNow + st, true)
                                }
                                cur = emptyList()
                            },
                            onDragCancel = { cur = emptyList() },
                        )
                    }
                    Tool.ERASE -> Modifier.pointerInput(tool) {
                        var local = strokesNow
                        detectDragGestures(
                            onDragStart = { local = strokesNow },
                            onDrag = { ch, _ ->
                                ch.consume()
                                val w = size.width.toFloat(); val h = size.height.toFloat()
                                val p = ch.position
                                val r = w * 0.04f
                                val kept = local.filter { st -> st.pts.none { q -> val dx = q.first * w - p.x; val dy = q.second * h - p.y; dx * dx + dy * dy < r * r } }
                                if (kept.size != local.size) { local = kept; onStrokesNow(kept, false) }
                            },
                        )
                    }
                    Tool.NOTE -> Modifier.pointerInput(tool) {
                        detectTapGestures { o -> onNote(-1, o.x / size.width, o.y / size.height) }
                    }
                    else -> Modifier
                },
            ),
        ) {
            fun draw(pts: List<Offset>, c: Color, wRel: Float) {
                if (pts.isEmpty()) return
                val path = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    pts.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(path, c, style = DrawStroke(width = wRel * size.width, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            strokes.forEach { st ->
                draw(st.pts.map { Offset(it.first * size.width, it.second * size.height) }, Color(st.color).copy(alpha = st.alpha), st.width)
            }
            if (cur.size > 1) draw(cur, color.copy(alpha = if (isHl) 0.4f else 1f), if (isHl) 0.03f else 0.0045f)
        }

        notes.forEachIndexed { idx, n ->
            Surface(
                modifier = Modifier.offset(mw * n.x.coerceIn(0f, 0.7f), mh * n.y.coerceIn(0f, 0.95f))
                    .widthIn(max = mw * 0.4f).clickable { onNote(idx, n.x, n.y) },
                color = Color(0xFFFFE680), shape = RoundedCornerShape(8.dp), shadowElevation = 2.dp,
            ) {
                Text(n.text, color = Color.Black, fontSize = 12.sp, modifier = Modifier.padding(6.dp), maxLines = 6, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

