package com.mahmoud.bookfinder.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.MessageDigest
import java.util.Locale

/** إعدادات التطبيق وتقدّم القراءة (SharedPreferences) */
object Prefs {
    private var sp: SharedPreferences? = null

    /** 0 = حسب النظام، 1 = فاتح، 2 = داكن */
    var theme by mutableIntStateOf(0)
        private set

    /** ar | en | fr */
    var lang by mutableStateOf("ar")
        private set

    /** وضع القراءة: 0 عادي، 1 ليلي، 2 ورقي */
    var readerMode by mutableIntStateOf(0)
        private set

    /** تعتيم القراءة 0..0.6 */
    var dim by mutableFloatStateOf(0f)
        private set

    var lastTitle by mutableStateOf("")
        private set
    var lastUrl by mutableStateOf("")
        private set

    fun init(ctx: Context) {
        val s = ctx.getSharedPreferences("bf_prefs", Context.MODE_PRIVATE)
        sp = s
        theme = s.getInt("theme", 0)
        val dev = Locale.getDefault().language
        lang = s.getString("lang", null) ?: if (dev == "fr" || dev == "en") dev else "ar"
        readerMode = s.getInt("rmode", 0)
        dim = s.getFloat("dim", 0f)
        lastTitle = s.getString("last_title", "") ?: ""
        lastUrl = s.getString("last_url", "") ?: ""
    }

    fun updateTheme(v: Int) { theme = v; sp?.edit()?.putInt("theme", v)?.apply() }
    fun updateLang(v: String) { lang = v; sp?.edit()?.putString("lang", v)?.apply() }
    fun updateReaderMode(v: Int) { readerMode = v; sp?.edit()?.putInt("rmode", v)?.apply() }
    fun updateDim(v: Float) { dim = v; sp?.edit()?.putFloat("dim", v)?.apply() }

    fun idOf(url: String): String =
        MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)

    fun page(id: String): Int = sp?.getInt("pg_$id", 0) ?: 0
    fun setPage(id: String, p: Int) { sp?.edit()?.putInt("pg_$id", p)?.apply() }

    fun setLast(title: String, url: String) {
        lastTitle = title; lastUrl = url
        sp?.edit()?.putString("last_title", title)?.putString("last_url", url)?.apply()
    }
}
