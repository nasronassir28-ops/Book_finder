package com.mahmoud.bookfinder.data

/** طلب كتاب مدرسي مفهوم من كلام المستخدم. stage: ‏1 ابتدائي، 2 متوسط، 3 ثانوي، 0 غير محدد */
data class SchoolQuery(val stage: Int, val year: Int, val subject: Subject?) {
    val stageName: String get() = when (stage) { 1 -> "ابتدائي"; 2 -> "متوسط"; 3 -> "ثانوي"; else -> "" }
    val yearName: String get() = QueryParser.yearNames.getOrNull(year - 1).orEmpty()

    /** الصيغة الموحّدة التي تُرسل إلى بقية المصادر */
    val canonical: String
        get() = listOf("كتاب", subject?.label.orEmpty(), if (year > 0) "السنة $yearName" else "", stageName, "الجزائر")
            .filter { it.isNotEmpty() }.joinToString(" ")

    val summary: String
        get() = listOf("كتاب مدرسي", subject?.label.orEmpty(), if (year > 0) "السنة $yearName" else "", stageName)
            .filter { it.isNotEmpty() }.joinToString("، ")
}

/** المادة: keys كلمات نعرفها بها في الطلب وفي أسماء الملفات (بعد التوحيد) */
data class Subject(val label: String, val search: String, val keys: List<String>)

object QueryParser {
    val yearNames = listOf("الأولى", "الثانية", "الثالثة", "الرابعة", "الخامسة")

    // الترتيب مهم: الأخص قبل الأعم
    private val subjects = listOf(
        Subject("الرياضيات", "الرياضيات", listOf("رياضيات", "math", "ماث")),
        Subject("التربية الإسلامية", "الإسلامية", listOf("اسلاميه")),
        Subject("التربية المدنية", "المدنية", listOf("مدنيه")),
        Subject("الأمازيغية", "الأمازيغية", listOf("اماز")),
        Subject("الفرنسية", "الفرنسية", listOf("فرنسيه", "francais", "français")),
        Subject("الإنجليزية", "الإنجليزية", listOf("انجليزيه", "انقليزيه", "anglais", "english")),
        Subject("اللغة العربية", "العربية OR القراءة", listOf("عربيه", "قراءه", "قرايه")),
        Subject("التاريخ", "التاريخ", listOf("تاريخ")),
        Subject("الجغرافيا", "الجغرافيا", listOf("جغرافيا")),
        Subject("الفيزياء", "الفيزياء", listOf("فيزيا")),
        Subject("العلوم الطبيعية", "الطبيعة", listOf("طبيعيه", "طبيعه")),
        Subject("الفلسفة", "الفلسفة", listOf("فلسفه")),
        Subject("التربية العلمية", "العلمية", listOf("علميه", "تكنولوجي", "علوم")),
    )

    private val fillers = setOf(
        "اريد", "نريد", "ابحث", "بغيت", "حاب", "نحوس", "على", "عن", "لي", "من", "فضلك", "ممكن",
        "هل", "يوجد", "اعطني", "اعطيني", "عطيني", "حمل", "تحميل",
    )

    /** يحذف كلمات الطلب من أول الجملة فقط حتى لا يُفسد عناوين الكتب */
    fun clean(q: String): String {
        val words = q.trim().split(Regex("\\s+"))
        val rest = words.dropWhile { BookRepo.norm(it) in fillers }.filter { !it.equals("pdf", true) }
        return if (rest.isEmpty()) q.trim() else rest.joinToString(" ")
    }

    private fun tokens(q: String): List<String> {
        val digits = q.map { c -> if (c in '٠'..'٩') '0' + (c - '٠') else c }.joinToString("")
        // "4متوسط" تصبح كلمتين
        val split = digits.replace(Regex("(\\d)(?=[\\u0621-\\u064A])"), "$1 ")
        return BookRepo.norm(split).split(" ").filter { it.isNotEmpty() }
    }

    private fun bare(t: String): String =
        if ((t.startsWith("ال") || t.startsWith("لل")) && t.length > 4) t.substring(2) else t

    fun school(q: String): SchoolQuery? {
        val toks = tokens(q)
        var stage = 0
        var year = 0
        var bookWord = false
        var yearWord = false
        toks.forEachIndexed { i, raw ->
            val t = bare(raw)
            val prev = bare(toks.getOrNull(i - 1).orEmpty())
            val code = Regex("^([1-5])(ap|am|as)$").find(t)
            when {
                code != null -> {
                    year = code.groupValues[1].toInt()
                    stage = when (code.groupValues[2]) { "ap" -> 1; "am" -> 2; else -> 3 }
                }
                t.startsWith("ابتداي") -> stage = 1
                (t == "متوسط" || t == "متوسطه") && prev != "بحر" && prev != "ابيض" -> stage = 2
                t.startsWith("ثانوي") -> stage = 3
                t == "bem" || t == "بيام" -> { stage = 2; year = 4 }
                t == "bac" || t == "باك" || t == "بكالوريا" -> { stage = 3; year = 3 }
                t in setOf("1", "2", "3", "4", "5") -> year = t.toInt()
                t == "اولي" -> year = 1
                t == "ثانيه" -> year = 2
                t == "ثالثه" -> year = 3
                t == "رابعه" -> year = 4
                t == "خامسه" -> year = 5
                t == "سنه" -> yearWord = true
                t in setOf("كتاب", "كتب", "مدرسي", "مدرسيه", "كراس", "livre", "book") -> bookWord = true
            }
        }
        val subject = subjects.firstOrNull { s -> toks.any { t -> s.keys.any { t.contains(it) } } }
        val isSchool = if (stage > 0) year > 0 || subject != null || bookWord
        else yearWord && year > 0 && (subject != null || bookWord)
        return if (isSchool) SchoolQuery(stage, year, subject) else null
    }
}
