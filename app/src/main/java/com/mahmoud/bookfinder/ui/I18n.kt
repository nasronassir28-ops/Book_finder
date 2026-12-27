package com.mahmoud.bookfinder.ui

import com.mahmoud.bookfinder.data.Lang
import com.mahmoud.bookfinder.data.Prefs
import com.mahmoud.bookfinder.data.Source

/** نص بحسب لغة التطبيق المختارة (قراءة Prefs.lang تجعل الواجهة تتحدّث فوراً) */
fun tr(ar: String, en: String, fr: String): String = when (Prefs.lang) {
    "en" -> en
    "fr" -> fr
    else -> ar
}

fun Source.title(): String = when (this) {
    Source.SCHOOL -> tr("الكتب المدرسية", "School books", "Manuels scolaires")
    Source.ARCHIVE -> tr("أرشيف الإنترنت", "Internet Archive", "Internet Archive")
    Source.GUTENBERG -> tr("مشروع غوتنبرغ", "Project Gutenberg", "Projet Gutenberg")
    Source.GOOGLE -> tr("كتب جوجل المجانية", "Free Google Books", "Livres Google gratuits")
    Source.ARABIC -> tr("مكتبات عربية ومدرسية", "Arabic & school libraries", "Bibliothèques arabes et scolaires")
    Source.WEB -> tr("ملفات PDF من الويب", "PDFs from the web", "PDF du web")
    Source.OAPEN -> tr("كتب علمية مفتوحة", "Open academic books", "Livres académiques ouverts")
    Source.OPEN -> tr("مكتبات عالمية مفتوحة", "Open world libraries", "Bibliothèques ouvertes")
}

fun Lang.title(): String = when (this) {
    Lang.AR -> tr("العربية", "Arabic", "Arabe")
    Lang.EN -> tr("الإنجليزية", "English", "Anglais")
    Lang.FR -> tr("الفرنسية", "French", "Français")
    Lang.ALL -> tr("كل اللغات", "All languages", "Toutes les langues")
}
