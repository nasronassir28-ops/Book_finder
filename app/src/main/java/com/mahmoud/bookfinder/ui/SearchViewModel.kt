package com.mahmoud.bookfinder.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mahmoud.bookfinder.data.Book
import com.mahmoud.bookfinder.data.BookRepo
import com.mahmoud.bookfinder.data.FilesState
import com.mahmoud.bookfinder.data.Lang
import com.mahmoud.bookfinder.data.Section
import com.mahmoud.bookfinder.data.Source
import com.mahmoud.bookfinder.data.Status
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

class SearchViewModel : ViewModel() {
    var query by mutableStateOf("")
    var author by mutableStateOf("")
    var lang by mutableStateOf(Lang.AR)
    var sources by mutableStateOf(Source.available.toSet())
    var loading by mutableStateOf(false)
        private set
    var status by mutableStateOf<Status?>(null)
        private set
    var sections by mutableStateOf<List<Section>>(emptyList())
        private set

    /** حالة جلب روابط الملفات لكتب أرشيف الإنترنت، بمفتاح معرّف الكتاب */
    val files = mutableStateMapOf<String, FilesState>()

    private var job: Job? = null

    /** سبب إغلاق التطبيق المفاجئ في المرة السابقة (إن وُجد) */
    var crashNote by mutableStateOf<String?>(null)

    init {
        // نستعيد آخر بحث بعد إغلاق التطبيق؛ النتائج تأتي من المخزن فتظهر فوراً
        runCatching {
            com.mahmoud.bookfinder.data.Store.loadLast()?.let { o ->
                val q = o.optString("q")
                if (q.isNotBlank() || o.optString("a").isNotBlank()) {
                    query = q
                    author = o.optString("a")
                    lang = Lang.entries.firstOrNull { it.name == o.optString("l") } ?: Lang.AR
                    val arr = o.optJSONArray("s")
                    val names = (0 until (arr?.length() ?: 0)).map { arr!!.getString(it) }
                    val picked = Source.available.filter { it.name in names }.toSet()
                    if (picked.isNotEmpty()) sources = picked
                    search()
                }
            }
        }
    }

    fun toggleSource(s: Source) {
        sources = if (s in sources) sources - s else sources + s
    }

    /** يوقف البحث الجاري ويُبقي ما وصل من نتائج */
    fun cancelSearch() {
        job?.cancel()
        loading = false
        val n = sections.sumOf { it.books.size }
        status = Status(if (n > 0) "أُلغي البحث. $n نتيجة وصلت قبل الإلغاء." else "أُلغي البحث.")
    }

    fun search() {
        val q = query.trim().ifEmpty { author.trim() }
        val au = if (query.isBlank()) "" else author.trim()
        if (q.isEmpty()) return
        if (sources.isEmpty()) {
            status = Status("اختر مصدراً واحداً على الأقل.", true)
            return
        }
        com.mahmoud.bookfinder.data.Store.saveLast(query.trim(), author.trim(), lang.name, sources.map { it.name })
        job?.cancel()
        files.clear()
        sections = emptyList()
        loading = true
        status = Status("جارٍ البحث...")

        // نفهم الطلب أولاً: هل هو كتاب مدرسي؟ وأي طور وسنة ومادة؟
        val school = com.mahmoud.bookfinder.data.QueryParser.school(q)
        val base = school?.canonical ?: com.mahmoud.bookfinder.data.QueryParser.clean(q)
        val understood = school?.let { "فهمت: ${it.summary}" }
        if (understood != null) status = Status("$understood — جارٍ البحث...")
        val chosen = Source.available.filter { it in sources }
        val picked = if (school != null) listOf(Source.SCHOOL) + chosen else chosen
        val l = lang
        job = viewModelScope.launch {
            var attempt = base
            var finalResults = LinkedHashMap<Source, Result<List<Book>>>()
            for (round in 0..1) {
                val results = LinkedHashMap<Source, Result<List<Book>>>()
                finalResults = results
                kotlinx.coroutines.coroutineScope {
                    picked.forEach { s ->
                        launch {
                            val r = try {
                                Result.success(BookRepo.search(s, if (s == Source.SCHOOL) q else attempt, l, au))
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Result.failure(e)
                            }
                            results[s] = r
                            sections = picked.mapNotNull { x -> results[x]?.getOrNull()?.takeIf { it.isNotEmpty() }?.let { Section(x, it) } }
                            if (results.size < picked.size) {
                                status = Status("جارٍ البحث... (${results.size}/${picked.size} مصادر)")
                            }
                        }
                    }
                }
                if (results.values.any { (it.getOrNull()?.size ?: 0) > 0 }) break
                val v = BookRepo.variant(base)
                if (round == 0 && v != null && v != attempt) {
                    status = Status("لا نتائج. أجرّب صيغة أخرى للكلمات...")
                    attempt = v
                } else break
            }
            loading = false
            val failed = ArrayList<String>()
            var firstErr = ""
            var total = 0
            var mandatoryFailed = 0
            finalResults.forEach { (s, r) ->
                val books = r.getOrNull()
                if (books == null) {
                    val ex = r.exceptionOrNull()
                    val msg = when (ex) {
                        is java.net.UnknownHostException, is java.net.ConnectException -> "لا يوجد اتصال بالإنترنت"
                        is java.net.SocketTimeoutException -> "انتهت مهلة الاتصال"
                        else -> {
                            val m = ex?.let { it.message ?: it.javaClass.simpleName }.orEmpty()
                            when {
                                "429" in m -> "الخدمة مشغولة مؤقتاً، أعد المحاولة بعد قليل"
                                "abort" in m || "reset" in m || "EOF" in m -> "انقطع الاتصال"
                                else -> m
                            }
                        }
                    }
                    if (!s.optional) { failed += s.label + " (" + msg + ")"; mandatoryFailed++ }
                    if (firstErr.isEmpty()) firstErr = msg
                } else total += books.size
            }
            val diag = ""
            val mandatory = picked.count { !it.optional }
            val answer = when {
                total == 0 && mandatory > 0 && mandatoryFailed == mandatory ->
                    Status("تعذر الاتصال بالمصادر ($firstErr). تحقق من الإنترنت ثم أعد المحاولة.", true)
                total == 0 -> Status("لا توجد نتيجة مطابقة تماماً لـ «$q». جرّب اسم المؤلف أو كلمات أقل." + (if (failed.isNotEmpty()) " (تعذر الاتصال بـ ${failed.joinToString("، ")})" else "") + diag)
                else -> Status("$total نتيجة" + (if (failed.isNotEmpty()) " — تعذر الاتصال بـ ${failed.joinToString("، ")}" else "") + diag)
            }
            status = if (understood != null) Status("$understood — ${answer.text}", answer.error) else answer
        }
    }

    fun loadFiles(id: String) {
        val cur = files[id]
        if (cur is FilesState.Loading || cur is FilesState.Ready) return
        files[id] = FilesState.Loading
        viewModelScope.launch {
            files[id] = try {
                FilesState.Ready(if (id.startsWith("http")) BookRepo.resolvePage(id) else BookRepo.archiveFiles(id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                FilesState.Failed
            }
        }
    }
}
