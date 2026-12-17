package com.mahmoud.bookfinder.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
    var lang by mutableStateOf(Lang.AR)
    var sources by mutableStateOf(Source.entries.toSet())
    var loading by mutableStateOf(false)
        private set
    var status by mutableStateOf<Status?>(null)
        private set
    var sections by mutableStateOf<List<Section>>(emptyList())
        private set

    /** حالة جلب روابط الملفات لكتب أرشيف الإنترنت، بمفتاح معرّف الكتاب */
    val files = mutableStateMapOf<String, FilesState>()

    private var job: Job? = null

    fun toggleSource(s: Source) {
        sources = if (s in sources) sources - s else sources + s
    }

    fun search() {
        val q = query.trim()
        if (q.isEmpty()) return
        if (sources.isEmpty()) {
            status = Status("اختر مصدراً واحداً على الأقل.", true)
            return
        }
        job?.cancel()
        files.clear()
        sections = emptyList()
        loading = true
        status = Status("جارٍ البحث...")

        val picked = Source.entries.filter { it in sources }
        val l = lang
        job = viewModelScope.launch {
            val results = picked.map { s ->
                async {
                    try {
                        Result.success(
                            when (s) {
                                Source.ARCHIVE -> BookRepo.archive(q, l)
                                Source.GUTENBERG -> BookRepo.gutenberg(q, l)
                                Source.GOOGLE -> BookRepo.google(q, l)
                                Source.ARABIC -> BookRepo.arabic(q)
                            },
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                }
            }.awaitAll()

            val ok = ArrayList<Section>()
            val failed = ArrayList<String>()
            var firstErr = ""
            var total = 0
            results.forEachIndexed { i, r ->
                val s = picked[i]
                val books = r.getOrNull()?.let { BookRepo.relevant(q, it) }
                if (books == null) {
                    failed += s.label + " (" + (r.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }.orEmpty()) + ")"
                    if (firstErr.isEmpty()) firstErr = r.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }.orEmpty()
                } else if (books.isNotEmpty()) {
                    total += books.size
                    ok += Section(s, books)
                }
            }
            sections = ok
            loading = false
            status = when {
                total == 0 && failed.size == picked.size ->
                    Status("تعذر الاتصال بالمصادر ($firstErr). تحقق من الإنترنت ثم أعد المحاولة.", true)
                total == 0 -> Status("لا توجد نتائج. جرّب كلمات أقصر أو اسم المؤلف. [تشخيص أرشيف: ${BookRepo.trace}]" + if (failed.isNotEmpty()) " (تعذر الاتصال بـ ${failed.joinToString("، ")})" else "")
                else -> Status("$total نتيجة" + if (failed.isNotEmpty()) " — تعذر الاتصال بـ ${failed.joinToString("، ")}" else "")
            }
        }
    }

    fun loadFiles(id: String) {
        val cur = files[id]
        if (cur is FilesState.Loading || cur is FilesState.Ready) return
        files[id] = FilesState.Loading
        viewModelScope.launch {
            files[id] = try {
                FilesState.Ready(BookRepo.archiveFiles(id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                FilesState.Failed
            }
        }
    }
}
