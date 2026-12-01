package ch.rolfwalker.leafdoc.api

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import ch.rolfwalker.leafdoc.core.Lang
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Sample data (Switzerland, fictitious) for the demo mode. Port of DemoData.swift. */
object DemoData {
    /** The demo appears in English when the app runs in English. */
    val isEnglish get() = Lang.isEnglish
    fun t(de: String): String = if (isEnglish) english[de] ?: de else de

    private val english = mapOf(
        "Finanzen" to "Finance", "Rechnung" to "Invoice", "Steuer" to "Tax", "Bezahlt" to "Paid", "Versicherung" to "Insurance", "Vertrag" to "Contract",
        "Gesundheit" to "Health", "Wohnen" to "Housing", "Nebenkosten" to "Utilities", "Miete" to "Rent", "Garantie" to "Warranty",
        "Steueramt Kanton Zürich" to "Zurich Tax Office", "Hausverwaltung Meier AG" to "Meier Property Management", "Zahnarztpraxis Dr. Frei" to "Dr. Frei Dental Clinic",
        "Elektro Kunz" to "Kunz Electric", "Elektra Zürich" to "Elektra Zurich", "Gesundheit+ Krankenkasse" to "Health+ Insurance", "Garage Brunner" to "Brunner Garage",
        "Rhenus Versicherung" to "Rhenus Insurance",
        "Police" to "Policy", "Verfügung" to "Assessment", "Abrechnung" to "Statement", "Kontoauszug" to "Bank statement", "Brief" to "Letter",
        "Versicherungen" to "Insurance", "Archiv" to "Archive",
        "Finanzen/{{ correspondent }}/{{ title }}" to "Finance/{{ correspondent }}/{{ title }}", "Wohnen/{{ created_year }}/{{ title }}" to "Housing/{{ created_year }}/{{ title }}",
        "Versicherungen/{{ title }}" to "Insurance/{{ title }}", "Gesundheit/{{ title }}" to "Health/{{ title }}", "Archiv/{{ created_year }}/{{ title }}" to "Archive/{{ created_year }}/{{ title }}",
        "Betrag" to "Amount", "Fällig am" to "Due date", "Vertragsnummer" to "Contract no.", "Priorität" to "Priority", "Hoch" to "High", "Niedrig" to "Low",
        "Offene Rechnungen" to "Open invoices", "Garantien" to "Warranties",
        "Rechnung Mobilabo Oktober 2026" to "Mobile plan invoice October 2026",
        "Police Hausrat 2027" to "Home contents policy 2027",
        "Steuerveranlagung 2025 – Verfügung" to "Tax assessment 2025 – Decision",
        "Nebenkostenabrechnung 2025" to "Utilities statement 2025",
        "Mietvertrag Bahnhofstrasse 12" to "Lease Bahnhofstrasse 12",
        "Rechnung Zahnarzt Dr. Frei" to "Dentist invoice Dr. Frei",
        "Garantie Waschmaschine W7" to "Warranty washing machine W7",
        "Stromrechnung Q3 2026" to "Electricity bill Q3 2026",
        "Kontoauszug September 2026" to "Bank statement September 2026",
        "Prämienrechnung Krankenkasse 2027" to "Health insurance premium 2027",
        "Service 60000 km – Rechnung" to "Car service 60,000 km – invoice",
        "Zusatzversicherung – Leistungsabrechnung" to "Supplementary insurance – benefit statement",
        "Rechnung Nr. 8841-2026 Mobilabo Flat Plus Rechnungsbetrag CHF 89.90 zahlbar bis 21.10.2026 IBAN CH93 0076 2011 6238 5295 7" to "Invoice no. 8841-2026 Mobilabo Flat Plus amount CHF 89.90 payable by 21.10.2026 IBAN CH93 0076 2011 6238 5295 7",
        "Versicherungspolice Hausrat und Privathaftpflicht Prämie 2027 CHF 412.50 Versicherungssumme CHF 80000 Beginn 1. Januar 2027" to "Insurance policy home contents and personal liability premium 2027 CHF 412.50 sum insured CHF 80000 start 1 January 2027",
        "Veranlagungsverfügung Staats- und Gemeindesteuern 2025 Steuerbetrag CHF 2184.00 Einsprachefrist 30 Tage" to "Tax assessment state and municipal taxes 2025 tax amount CHF 2184.00 objection period 30 days",
        "Nebenkostenabrechnung 1.1. bis 31.12.2025 Heizung Wasser Hauswart Nachzahlung CHF 318.20 Bahnhofstrasse 12 3. OG" to "Utilities statement 1.1. to 31.12.2025 heating water caretaker additional payment CHF 318.20 Bahnhofstrasse 12 3rd floor",
        "Mietvertrag für Wohnraum 3.5 Zimmer Nettomiete CHF 2140 pro Monat Kündigungsfrist 3 Monate Mietbeginn 1. April 2024" to "Residential lease 3.5 rooms net rent CHF 2140 per month notice period 3 months start 1 April 2024",
        "Rechnung zahnärztliche Behandlung Kontrolle Dentalhygiene Füllung 46 Total CHF 645.00 Rückerstattung Zusatzversicherung prüfen" to "Invoice dental treatment checkup hygiene filling 46 total CHF 645.00 check supplementary insurance refund",
        "Kaufbeleg und Garantiekarte Waschmaschine W7 Eco 9 kg Garantie 5 Jahre bis 14.11.2028 Kaufpreis CHF 1149" to "Receipt and warranty card washing machine W7 Eco 9 kg warranty 5 years until 14.11.2028 price CHF 1149",
        "Stromrechnung 3. Quartal 2026 Verbrauch 421 kWh Total CHF 142.35 bezahlt per eBill am 28.9.2026" to "Electricity bill Q3 2026 consumption 421 kWh total CHF 142.35 paid via eBill on 28.9.2026",
        "Kontoauszug Privatkonto Saldo per 30.9.2026 CHF 8412.77 31 Buchungen" to "Bank statement private account balance 30.9.2026 CHF 8412.77 31 transactions",
        "Prämienrechnung obligatorische Krankenpflegeversicherung 2027 monatlich CHF 402.80 Franchise CHF 1500" to "Premium invoice mandatory health insurance 2027 monthly CHF 402.80 deductible CHF 1500",
        "Servicearbeiten 60000 km Ölwechsel Bremsflüssigkeit Zahnriemen Total CHF 786.40" to "Service work 60000 km oil change brake fluid timing belt total CHF 786.40",
        "Leistungsabrechnung Zusatzversicherung Ambulant Erstattung CHF 310.00 für Rechnung Dr. Frei vom 19.9." to "Benefit statement supplementary insurance outpatient refund CHF 310.00 for invoice Dr. Frei dated 19.9.",
        "Kaufbeleg" to "Receipt",
    )
    private val monthsDE = listOf("Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September")
    private val monthsEN = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September")

    fun tags() = listOf(
        ApiTag(1, t("Inbox"), "#0a84ff", isInboxTag = true),
        ApiTag(2, t("Finanzen"), "#0ea5a4"),
        ApiTag(3, t("Rechnung"), "#ff3b30", parent = 2),
        ApiTag(4, t("Steuer"), "#ff9500", parent = 2),
        ApiTag(5, t("Bezahlt"), "#2fb457", parent = 2),
        ApiTag(6, t("Versicherung"), "#5e5ce6"),
        ApiTag(7, t("Vertrag"), "#af52de"),
        ApiTag(8, t("Gesundheit"), "#ff2d55"),
        ApiTag(9, t("Wohnen"), "#a2845e"),
        ApiTag(10, t("Nebenkosten"), "#c08a3e", parent = 9),
        ApiTag(11, t("Miete"), "#8d6e63", parent = 9),
        ApiTag(12, t("Garantie"), "#64748b"),
        ApiTag(13, t("Auto"), "#0284c7"),
    )

    fun correspondents() = listOf(
        "Alpentel AG", "Rhenus Versicherung", "Steueramt Kanton Zürich", "Hausverwaltung Meier AG", "Zahnarztpraxis Dr. Frei",
        "Elektro Kunz", "Elektra Zürich", "Seebank", "Gesundheit+ Krankenkasse", "Garage Brunner",
    ).mapIndexed { i, n -> ApiCorrespondent(i + 1, t(n)) }

    fun documentTypes() = listOf("Rechnung", "Police", "Verfügung", "Abrechnung", "Vertrag", "Garantie", "Kontoauszug", "Brief")
        .mapIndexed { i, n -> ApiDocumentType(i + 1, t(n)) }

    fun storagePaths() = listOf(
        ApiStoragePath(1, t("Finanzen"), t("Finanzen/{{ correspondent }}/{{ title }}")),
        ApiStoragePath(2, t("Wohnen"), t("Wohnen/{{ created_year }}/{{ title }}")),
        ApiStoragePath(3, t("Versicherungen"), t("Versicherungen/{{ title }}")),
        ApiStoragePath(4, t("Gesundheit"), t("Gesundheit/{{ title }}")),
        ApiStoragePath(5, t("Archiv"), t("Archiv/{{ created_year }}/{{ title }}")),
    )

    fun customFields() = listOf(
        ApiCustomField(1, t("Betrag"), "monetary"),
        ApiCustomField(2, t("Fällig am"), "date"),
        ApiCustomField(3, t("Bezahlt"), "boolean"),
        ApiCustomField(4, t("Vertragsnummer"), "string"),
        ApiCustomField(5, t("Priorität"), "select", JsonObject(mapOf("select_options" to JsonArray(listOf(
            jsonObj("id" to JsonPrimitive("a1"), "label" to JsonPrimitive(t("Hoch"))),
            jsonObj("id" to JsonPrimitive("a2"), "label" to JsonPrimitive(t("Normal"))),
            jsonObj("id" to JsonPrimitive("a3"), "label" to JsonPrimitive(t("Niedrig"))),
        ))))),
    )

    fun savedViews() = listOf(
        ApiSavedView(1, t("Offene Rechnungen"), true, true, "created", true, listOf(ApiFilterRule(6, "3"))),
        ApiSavedView(2, t("Steuer"), true, true, "created", true, listOf(ApiFilterRule(6, "4"))),
        ApiSavedView(3, t("Garantien"), false, true, "created", true, listOf(ApiFilterRule(6, "12"))),
    )

    private fun cf(amount: Double?, due: String?, paid: Boolean?): List<ApiCustomFieldValue>? {
        amount ?: return null
        val v = mutableListOf(ApiCustomFieldValue(1, JsonPrimitive(String.format(Locale.US, "CHF%.2f", amount))))
        due?.let { v += ApiCustomFieldValue(2, JsonPrimitive(it)) }
        paid?.let { v += ApiCustomFieldValue(3, JsonPrimitive(it)) }
        return v
    }

    private fun doc(id: Int, title: String, corr: Int, type: Int, tags: List<Int>, created: String, asn: Int?, pages: Int, path: Int? = null,
                    amount: Double? = null, due: String? = null, paid: Boolean? = null, content: String): ApiDocument {
        val c = LocalDate.parse(created)
        val modified = c.atTime(9, 0).atZone(java.time.ZoneId.systemDefault()).toOffsetDateTime().toString()
        val added = c.atTime(8, 0).atZone(java.time.ZoneId.systemDefault()).toOffsetDateTime().toString()
        return ApiDocument(id, title, content, corr, type, path, tags, created, modified, added, asn, title.replace(" ", "_") + ".pdf", pages, emptyList(), cf(amount, due, paid))
    }

    fun documents(): List<ApiDocument> {
        val list = mutableListOf(
            doc(1, t("Rechnung Mobilabo Oktober 2026"), 1, 1, listOf(1, 3), "2026-10-01", 1246, 2, 1, 89.90, "2026-10-21", false,
                t("Rechnung Nr. 8841-2026 Mobilabo Flat Plus Rechnungsbetrag CHF 89.90 zahlbar bis 21.10.2026 IBAN CH93 0076 2011 6238 5295 7")),
            doc(2, t("Police Hausrat 2027"), 2, 2, listOf(1, 6), "2026-09-30", 1245, 6, 3, 412.50, "2026-11-15", false,
                t("Versicherungspolice Hausrat und Privathaftpflicht Prämie 2027 CHF 412.50 Versicherungssumme CHF 80000 Beginn 1. Januar 2027")),
            doc(3, t("Steuerveranlagung 2025 – Verfügung"), 3, 3, listOf(4), "2026-09-28", 1244, 4, 1, 2184.00, "2026-11-30", false,
                t("Veranlagungsverfügung Staats- und Gemeindesteuern 2025 Steuerbetrag CHF 2184.00 Einsprachefrist 30 Tage")),
            doc(4, t("Nebenkostenabrechnung 2025"), 4, 4, listOf(10, 3), "2026-09-24", 1243, 3, 2, 318.20, "2026-10-31", false,
                t("Nebenkostenabrechnung 1.1. bis 31.12.2025 Heizung Wasser Hauswart Nachzahlung CHF 318.20 Bahnhofstrasse 12 3. OG")),
            doc(5, t("Mietvertrag Bahnhofstrasse 12"), 4, 5, listOf(7, 11), "2024-03-02", 1102, 8, 2,
                content = t("Mietvertrag für Wohnraum 3.5 Zimmer Nettomiete CHF 2140 pro Monat Kündigungsfrist 3 Monate Mietbeginn 1. April 2024")),
            doc(6, t("Rechnung Zahnarzt Dr. Frei"), 5, 1, listOf(1, 3, 8), "2026-09-19", 1242, 1, 4, 645.00, "2026-10-19", false,
                t("Rechnung zahnärztliche Behandlung Kontrolle Dentalhygiene Füllung 46 Total CHF 645.00 Rückerstattung Zusatzversicherung prüfen")),
            doc(7, t("Garantie Waschmaschine W7"), 6, 6, listOf(12), "2023-11-14", 988, 2, 5,
                content = t("Kaufbeleg und Garantiekarte Waschmaschine W7 Eco 9 kg Garantie 5 Jahre bis 14.11.2028 Kaufpreis CHF 1149")),
            doc(8, t("Stromrechnung Q3 2026"), 7, 1, listOf(3, 5), "2026-09-12", 1239, 2, 1, 142.35, "2026-10-02", true,
                t("Stromrechnung 3. Quartal 2026 Verbrauch 421 kWh Total CHF 142.35 bezahlt per eBill am 28.9.2026")),
            doc(9, t("Kontoauszug September 2026"), 8, 7, listOf(2), "2026-10-01", 1247, 3, 1,
                content = t("Kontoauszug Privatkonto Saldo per 30.9.2026 CHF 8412.77 31 Buchungen")),
            doc(10, t("Prämienrechnung Krankenkasse 2027"), 9, 1, listOf(8, 3), "2026-09-08", 1236, 2, 4, 402.80, "2026-12-31", false,
                t("Prämienrechnung obligatorische Krankenpflegeversicherung 2027 monatlich CHF 402.80 Franchise CHF 1500")),
            doc(11, t("Service 60000 km – Rechnung"), 10, 1, listOf(13, 3, 5), "2026-08-21", 1221, 1, 1, 786.40, "2026-09-05", true,
                t("Servicearbeiten 60000 km Ölwechsel Bremsflüssigkeit Zahnriemen Total CHF 786.40")),
            doc(12, t("Zusatzversicherung – Leistungsabrechnung"), 9, 4, listOf(8, 6), "2026-07-30", 1198, 2, 4, 310.00, null, true,
                t("Leistungsabrechnung Zusatzversicherung Ambulant Erstattung CHF 310.00 für Rechnung Dr. Frei vom 19.9.")),
        )
        // Older monthly invoices as filler, so lists and charts look realistic.
        val months = if (isEnglish) monthsEN else monthsDE
        var id = 13
        months.forEachIndexed { i, m ->
            val mm = "%02d".format(i + 1)
            list += doc(id, if (isEnglish) "Mobile plan invoice $m 2026" else "Rechnung Mobilabo $m 2026", 1, 1, listOf(3, 5), "2026-$mm-02", 1100 + id, 2, 1, 89.90, "2026-$mm-22", true,
                if (isEnglish) "Mobile plan invoice $m 2026 Mobilabo Flat Plus amount CHF 89.90 paid" else "Rechnung Mobilabo $m 2026 Mobilabo Flat Plus Betrag CHF 89.90 bezahlt"); id++
            val amt = listOf(142.35, 118.9, 131.2, 99.5, 87.4, 76.1, 92.8, 104.2, 138.0)[i]
            val a = String.format(Locale.US, "%.2f", amt)
            list += doc(id, if (isEnglish) "Electricity bill $m 2026" else "Stromrechnung $m 2026", 7, 1, listOf(3, 5), "2026-$mm-12", 1100 + id, 1, 1, amt, "2026-$mm-${if (i == 1) "28" else "30"}", true,
                if (isEnglish) "Electricity bill $m 2026 consumption total CHF $a paid" else "Stromrechnung $m 2026 Verbrauch Total CHF $a bezahlt"); id++
        }
        // Older years, so the yearly chart shows something
        data class Old(val de: String, val en: String, val corr: Int, val type: Int, val tags: List<Int>)
        val older = listOf(
            Old("Steuerrechnung", "Tax bill", 3, 3, listOf(4)), Old("Versicherungspolice", "Insurance policy", 2, 2, listOf(6)), Old("Kontoauszug", "Bank statement", 8, 7, listOf(2)),
            Old("Nebenkostenabrechnung", "Utilities statement", 4, 4, listOf(10)), Old("Rechnung Elektro", "Electrical invoice", 6, 1, listOf(3, 5)), Old("Arztrechnung", "Doctor invoice", 5, 1, listOf(8, 3)),
        )
        val perYear = sortedMapOf(2019 to 5, 2020 to 8, 2021 to 11, 2022 to 14, 2023 to 17, 2024 to 20, 2025 to 24)
        var oid = 100
        for ((year, count) in perYear) {
            for (n in 0 until count) {
                val o = older[(n + year) % older.size]
                val month = (n * 5) % 12 + 1; val day = (n * 3) % 27 + 1
                val title = "${if (isEnglish) o.en else o.de} $year-${"%02d".format(month)}"
                list += doc(oid, title, o.corr, o.type, o.tags, "%04d-%02d-%02d".format(year, month, day), null, 1 + n % 3, 5, content = title); oid++
            }
        }
        return list
    }
}

/** Creates a simple but realistic-looking PDF per document (demo mode only). */
object DemoPdf {
    fun make(title: String, sender: String, address: String, accent: Int, pages: Int, amount: Double?, date: LocalDate, seed: Int): ByteArray {
        val en = DemoData.isEnglish
        val doc = PdfDocument()
        val gray = Color.rgb(209, 209, 209)
        val df = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(if (en) Locale.US else Locale.forLanguageTag("de-CH"))
        val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        fun paint(size: Float, b: Boolean = false, color: Int = Color.BLACK) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; typeface = if (b) bold else Typeface.DEFAULT; this.color = color }
        for (p in 1..maxOf(1, pages)) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, p).create())
            val c = page.canvas
            val fill = Paint(Paint.ANTI_ALIAS_FLAG)
            fill.color = accent
            c.drawRoundRect(RectF(56f, 52f, 90f, 86f), 7f, 7f, fill)
            c.drawText(sender, 100f, 76f, paint(20f, true))
            c.drawText(address, 100f, 92f, paint(9f, color = Color.GRAY))
            fun bar(y: Float, w: Float, dark: Boolean = false) {
                fill.color = if (dark) Color.rgb(179, 179, 179) else gray
                c.drawRoundRect(RectF(56f, y, 56f + w, y + 7f), 3.5f, 3.5f, fill)
            }
            if (p == 1) {
                bar(150f, 150f, true); bar(166f, 120f); bar(182f, 140f)
                c.drawText("${if (en) "Zurich" else "Zürich"}, ${df.format(date)}", 56f, 236f, paint(10f, color = Color.DKGRAY))
                StaticLayout.Builder.obtain(title, 0, title.length, paint(22f, true), 480).build().also { c.save(); c.translate(56f, 252f); it.draw(c); c.restore() }
                val letter = if (en) "Dear Mr. Walker,\n\nthank you for your trust. Below you will find the details of this letter."
                else "Sehr geehrter Herr Walker,\n\nbesten Dank für Ihr Vertrauen. Nachfolgend finden Sie die Einzelheiten zu diesem Schreiben."
                StaticLayout.Builder.obtain(letter, 0, letter.length, paint(12f), 480).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
                    .also { c.save(); c.translate(56f, 320f); it.draw(c); c.restore() }
                var y = 400f
                for (i in 0 until 4) { bar(y, (300 + ((seed + i * 53) % 180)).toFloat()); y += 18f }
                if (amount != null) {
                    y += 14f
                    val rows = listOf((if (en) "Item 1 · Service" else "Position 1 · Leistung") to amount * 0.62, (if (en) "Item 2 · Base fee" else "Position 2 · Grundgebühr") to amount * 0.30,
                        (if (en) "VAT 8.1 %" else "MWST 8.1 %") to amount * 0.08)
                    fill.color = Color.rgb(191, 191, 191); c.drawRect(56f, y, 536f, y + 1f, fill); y += 18f
                    for ((label, v) in rows) {
                        c.drawText(label, 60f, y, paint(12f)); c.drawText(String.format(Locale.US, "%.2f", v), 490f, y, paint(12f)); y += 22f
                    }
                    c.drawRect(56f, y - 12f, 536f, y - 11f, fill); y += 8f
                    c.drawText("Total", 60f, y, paint(14f, true)); c.drawText(String.format(Locale.US, "CHF %.2f", amount), 450f, y, paint(14f, true))
                }
            } else {
                c.drawText(if (p == 2) (if (en) "General terms" else "Allgemeine Bestimmungen") else (if (en) "Appendix ${p - 1}" else "Anhang ${p - 1}"), 56f, 146f, paint(18f, true))
                var y = 170f
                for (i in 0 until 14) { bar(y, (280 + ((seed * (p + 1) + i * 71) % 200)).toFloat()); y += 18f }
            }
            c.drawText("$sender · ${if (en) "Page" else "Seite"} $p / $pages", 56f, 810f, paint(9f, color = Color.GRAY))
            doc.finishPage(page)
        }
        return ByteArrayOutputStream().also { doc.writeTo(it); doc.close() }.toByteArray()
    }

    /** Image as a one-page PDF */
    fun fromImage(img: Bitmap): ByteArray = ch.rolfwalker.leafdoc.store.PdfTools.imagesToPdf(listOf(img))
}
