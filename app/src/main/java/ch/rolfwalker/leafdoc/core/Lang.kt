package ch.rolfwalker.leafdoc.core

import android.content.Context
import android.content.SharedPreferences
import android.text.format.DateUtils
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Currency
import java.util.Locale

/** App language: follows the per-app language of Android (Settings → Apps → Leafdoc → Language), German or English. */
object Lang {
    @Volatile var locale: Locale = Locale.getDefault()
        private set
    val isEnglish: Boolean get() = locale.language != "de"

    fun update(ctx: Context) {
        val l = ctx.resources.configuration.locales[0] ?: Locale.getDefault()
        // German keeps the device region (de-CH, de-DE …); everything else is English with Swiss conventions.
        locale = if (l.language == "de") l else Locale.Builder().setLanguage("en").setRegion(l.country.ifEmpty { "CH" }).build()
    }

    fun string(key: String): String {
        AndroidTexts.map[key]?.let { return if (isEnglish) it.second else it.first }
        return if (isEnglish) Strings.en[key] ?: key else key
    }
}

/** Translates a key (German text of the iOS app) into the app language: `L("Inbox")`, `L("%d S.", n)`. */
fun L(key: String): String = Lang.string(key)
fun L(key: String, vararg args: Any?): String = String.format(Lang.locale, Lang.string(key), *args)

/** Android-only text that has no key in the iOS catalog. */
fun tr(de: String, en: String): String = if (Lang.isEnglish) en else de

/** SharedPreferences with an observable revision, so Compose re-reads values after a change. */
object Prefs {
    private lateinit var sp: SharedPreferences
    var revision by mutableIntStateOf(0)
        private set

    fun init(ctx: Context) { sp = ctx.getSharedPreferences("leafdoc", Context.MODE_PRIVATE) }

    fun string(k: String): String? { revision; return sp.getString(k, null) }
    fun bool(k: String, def: Boolean = false): Boolean { revision; return sp.getBoolean(k, def) }
    fun long(k: String, def: Long = 0): Long { revision; return sp.getLong(k, def) }

    fun set(k: String, v: String?) { sp.edit().apply { if (v == null) remove(k) else putString(k, v) }.apply(); revision++ }
    fun set(k: String, v: Boolean) { sp.edit().putBoolean(k, v).apply(); revision++ }
    fun set(k: String, v: Long) { sp.edit().putLong(k, v).apply(); revision++ }
    fun remove(k: String) { sp.edit().remove(k).apply(); revision++ }
}

enum class DateOrder(val raw: String, val pattern: String?) {
    SYSTEM("system", null), DMY("dmy", "dd.MM.yyyy"), MDY("mdy", "MM/dd/yyyy"), YMD("ymd", "yyyy-MM-dd");
    companion object { fun of(s: String?) = entries.firstOrNull { it.raw == s } ?: SYSTEM }
}

enum class TimeFormat(val raw: String) {
    SYSTEM("system"), H24("h24"), H12("h12");
    companion object { fun of(s: String?) = entries.firstOrNull { it.raw == s } ?: SYSTEM }
}

/** Date and time format of the app (AppFormat.swift). Default follows the device; numbers and currencies are unaffected. */
object AppFormat {
    val dateOrder: DateOrder get() = DateOrder.of(Prefs.string("dateOrder"))
    val timeFormat: TimeFormat get() = TimeFormat.of(Prefs.string("timeFormat"))

    fun setDateOrder(o: DateOrder) = Prefs.set("dateOrder", o.raw)
    fun setTimeFormat(t: TimeFormat) = Prefs.set("timeFormat", t.raw)

    private fun datePattern(o: DateOrder): String = o.pattern ?: if (Lang.locale.language == "de") "dd.MM.yyyy" else "d MMM yyyy"
    private fun timePattern(t: TimeFormat): String = when (t) {
        TimeFormat.H24 -> "HH:mm"
        TimeFormat.H12 -> "h:mm a"
        TimeFormat.SYSTEM -> if (android.text.format.DateFormat.is24HourFormat(appContext)) "HH:mm" else "h:mm a"
    }

    fun formatter(date: DateOrder?, time: TimeFormat?): DateTimeFormatter =
        DateTimeFormatter.ofPattern(listOfNotNull(date?.let { datePattern(it) }, time?.let { timePattern(it) }).joinToString(" "), Lang.locale)

    fun date(d: LocalDate): String = formatter(dateOrder, null).format(d)
    fun date(ms: Long): String = date(ms.localDate)
    fun dateTime(ms: Long): String = formatter(dateOrder, timeFormat).format(ms.localDateTime)
    fun time(ms: Long): String = formatter(null, timeFormat).format(ms.localDateTime)

    /** Short date in lists: with an own choice numeric with year, otherwise day and month like the device ("1. Okt."). */
    fun shortDay(ms: Long): String =
        if (dateOrder == DateOrder.SYSTEM) DateTimeFormatter.ofPattern(if (Lang.locale.language == "de") "d. MMM" else "d MMM", Lang.locale).format(ms.localDate) else date(ms)
    fun longDay(ms: Long): String =
        if (dateOrder == DateOrder.SYSTEM) DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(Lang.locale).format(ms.localDate) else date(ms)
    fun monthTitle(ms: Long): String = DateTimeFormatter.ofPattern("LLLL yyyy", Lang.locale).format(ms.localDate)
        .replaceFirstChar { it.titlecase(Lang.locale) }

    fun example(order: DateOrder, time: TimeFormat): String = formatter(order, time).format(LocalDateTime.of(2026, 12, 31, 14, 30))

    lateinit var appContext: Context
}

val Long.localDate: LocalDate get() = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()
val Long.localDateTime: LocalDateTime get() = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDateTime()
val LocalDate.epochMs: Long get() = atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

object Fmt {
    /** Amount with currency; without a code the currency of the device region. */
    fun money(v: Double, code: String? = null): String {
        val f = NumberFormat.getCurrencyInstance(Lang.locale)
        runCatching { f.currency = Currency.getInstance(code ?: Currency.getInstance(Locale.getDefault()).currencyCode) }
            .onFailure { runCatching { f.currency = Currency.getInstance("CHF") } }
        return f.format(v)
    }

    fun number(v: Int): String = NumberFormat.getIntegerInstance(Lang.locale).format(v)

    fun bytes(b: Long): String {
        if (b < 1000) return "$b B"
        val units = listOf("KB", "MB", "GB", "TB")
        var v = b.toDouble()
        var i = -1
        while (v >= 1000 && i < units.lastIndex) { v /= 1000; i++ }
        val nf = NumberFormat.getNumberInstance(Lang.locale).apply { maximumFractionDigits = if (v < 10) 1 else 0 }
        return "${nf.format(v)} ${units[i]}"
    }

    /** "vor 5 Minuten" / "5 minutes ago" */
    fun relative(ms: Long): String {
        val now = System.currentTimeMillis()
        if (now - ms in 0..59_000) return tr("gerade eben", "just now")
        return DateUtils.getRelativeTimeSpanString(ms, now, DateUtils.MINUTE_IN_MILLIS).toString()
    }

    /** Free space on the device (warning for «all offline»). */
    fun freeSpace(ctx: Context): Long = ctx.filesDir.usableSpace
}
