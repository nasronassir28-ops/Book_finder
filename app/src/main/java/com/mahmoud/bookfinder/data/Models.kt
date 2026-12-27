package com.mahmoud.bookfinder.data

enum class Source(val label: String, val optional: Boolean = false) {
    /** لا يظهر ضمن خيارات المصادر؛ يُفعّل تلقائياً عند طلب كتاب مدرسي */
    SCHOOL("الكتب المدرسية", optional = true),
    ARCHIVE("أرشيف الإنترنت"),
    GUTENBERG("مشروع غوتنبرغ"),
    GOOGLE("كتب جوجل المجانية"),
    ARABIC("مكتبات عربية ومدرسية", optional = true),
    WEB("ملفات PDF من الويب", optional = true),
    OAPEN("كتب علمية مفتوحة", optional = true),
    OPEN("مكتبات عالمية مفتوحة", optional = true);

    companion object {
        /** نسخة Google Play: مصادر قانونية فقط. النسخة الكاملة: كل المصادر */
        val available: List<Source> =
            if (com.mahmoud.bookfinder.BuildConfig.FULL) entries.filter { it != SCHOOL }
            else listOf(ARCHIVE, GUTENBERG, GOOGLE, OAPEN)
    }
}

/** رموز اللغة لكل مصدر (نفس جدول LANG في نسخة الويب) */
enum class Lang(val label: String, val gutenberg: String?, val archive: String?, val google: String?, val archiveName: String? = null) {
    AR("العربية", "ar", "ara", "ar", "Arabic"),
    EN("الإنجليزية", "en", "eng", "en", "English"),
    FR("الفرنسية", "fr", "fre", "fr", "French"),
    ALL("كل اللغات", null, null, null),
}

data class DownloadLink(
    val label: String,
    val url: String,
    val main: Boolean = false,
    val size: String = "",
    val page: Boolean = false,
)

data class Book(
    val key: String,
    val title: String,
    val author: String,
    val cover: String?,
    val links: List<DownloadLink>,
    /** معرّف الكتاب في أرشيف الإنترنت: روابط ملفاته تُجلب عند الحاجة */
    val archiveId: String? = null,
    /** صفحة ويب يُستخرج منها رابط الملف المباشر عند الحاجة */
    val resolveUrl: String? = null,
)

data class Section(val source: Source, val books: List<Book>)

data class Status(val text: String, val error: Boolean = false)

sealed interface FilesState {
    data object Loading : FilesState
    data class Ready(val links: List<DownloadLink>) : FilesState
    data object Failed : FilesState
}
