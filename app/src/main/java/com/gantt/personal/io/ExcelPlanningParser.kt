package com.gantt.personal.io

import java.text.Normalizer
import java.time.DateTimeException
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Une date lue dans le fichier, éventuellement invalide ou ambiguë. */
data class ImportedDate(
    val raw: String,
    val day: Long?,
    /** Problème bloquant (date inexistante, illisible, manquante) : correction obligatoire. */
    val error: String? = null,
    /** Point d'attention non bloquant (interprétation d'un texte, année sur 2 chiffres...). */
    val warning: String? = null,
)

data class ImportedTask(
    val rowNumber: Int,
    val title: String,
    val progress: Int,
    val start: ImportedDate,
    val end: ImportedDate,
    val progressWarning: String? = null,
)

data class ImportedGroup(val rowNumber: Int, val name: String, val tasks: List<ImportedTask>)

data class IgnoredRow(val rowNumber: Int, val text: String, val reason: String)

data class ImportPreview(
    val sheetName: String,
    val groups: List<ImportedGroup>,
    val ignored: List<IgnoredRow>,
) {
    val taskCount: Int get() = groups.sumOf { it.tasks.size }
    val errorCount: Int get() = groups.sumOf { g -> g.tasks.count { it.start.error != null || it.end.error != null } }
}

/**
 * Interprète la feuille « PlanningProjet » :
 *  - colonne B : intitulé de la tâche ou du groupe,
 *  - colonne C : avancement (décimal : 0,4 = 40 %),
 *  - colonne D : début, colonne E : fin, colonne G : durée (ignorée, recalculée).
 * Les lignes de titre (texte seul) sont des groupes. Les colonnes suivantes (grille
 * temporelle), les cellules d'instructions et les lignes vides sont ignorées.
 */
object ExcelPlanningParser {
    const val DEFAULT_SHEET = "PlanningProjet"
    private const val COL_TITLE = 2
    private const val COL_PROGRESS = 3
    private const val COL_START = 4
    private const val COL_END = 5
    private const val UNGROUPED = "Sans groupe"

    fun parse(workbook: XlsxWorkbook): ImportPreview {
        val sheet = workbook.sheetLike(DEFAULT_SHEET)
            ?: workbook.sheetNames.firstOrNull()?.let { workbook.sheet(it) }
            ?: throw XlsxFormatException("Le classeur ne contient aucune feuille.")
        return parse(sheet, workbook.date1904)
    }

    fun parse(sheet: XlsxSheet, date1904: Boolean): ImportPreview {
        val rowsNums = sheet.rowNumbers
        val headerRow = rowsNums.firstOrNull { r -> isHeaderRow(sheet.row(r)) }
        val ignored = ArrayList<IgnoredRow>()

        data class MutableGroup(val row: Int, val name: String, val tasks: MutableList<ImportedTask> = ArrayList())

        val groups = ArrayList<MutableGroup>()
        var current: MutableGroup? = null

        for (r in rowsNums) {
            if (headerRow != null && r <= headerRow) continue
            val title = sheet.cell(r, COL_TITLE)?.text?.normalizeSpaces().orEmpty()
            if (title.isEmpty()) continue
            val c = sheet.cell(r, COL_PROGRESS)
            val d = sheet.cell(r, COL_START)
            val e = sheet.cell(r, COL_END)
            val hasDates = d != null || e != null

            if (isInstruction(title)) {
                ignored += IgnoredRow(r, title, "Instruction du modèle Excel")
                continue
            }
            if (!hasDates) {
                // Ligne de titre (texte sans dates) : nouveau groupe.
                current = MutableGroup(r, title).also { groups += it }
                continue
            }
            val g = current ?: MutableGroup(r, UNGROUPED).also { groups += it; current = it }
            val (progress, pWarn) = parseProgress(c)
            var start = parseDate(d, date1904, "début")
            var end = parseDate(e, date1904, "fin")
            if (start.day != null && end.day != null && end.day!! < start.day!!) {
                end = end.copy(error = "La fin (${end.raw}) est antérieure au début (${start.raw}).")
            }
            g.tasks += ImportedTask(r, title, progress, start, end, pWarn)
        }

        val result = ArrayList<ImportedGroup>()
        for (g in groups) {
            if (g.tasks.isEmpty()) ignored += IgnoredRow(g.row, g.name, "Titre sans tâche associée")
            else result += ImportedGroup(g.row, g.name, g.tasks.toList())
        }
        return ImportPreview(sheet.name, result, ignored.sortedBy { it.rowNumber })
    }

    // ------------------------------------------------------------------ Avancement

    fun parseProgress(cell: XlsxCell?): Pair<Int, String?> {
        if (cell == null) return 0 to null
        cell.number?.let { v -> return fromNumber(v, cell.text) }
        val t = cell.text.trim().replace(' ', ' ')
        val hasPercent = t.contains('%')
        val num = t.replace("%", "").replace(" ", "").replace(',', '.').toDoubleOrNull()
            ?: return 0 to "Avancement illisible « ${cell.text} », 0 % retenu."
        return if (hasPercent) clampPct(num.roundToInt(), cell.text) else fromNumber(num, cell.text)
    }

    private fun fromNumber(v: Double, raw: String): Pair<Int, String?> =
        if (v in 0.0..1.0) clampPct((v * 100).roundToInt(), raw)
        else clampPct(v.roundToInt(), raw).let { (p, w) -> p to (w ?: "Avancement « $raw » interprété comme $p %.") }

    private fun clampPct(p: Int, raw: String): Pair<Int, String?> =
        if (p in 0..100) p to null else p.coerceIn(0, 100) to "Avancement « $raw » hors limites, ramené à ${p.coerceIn(0, 100)} %."

    // ------------------------------------------------------------------ Dates

    fun parseDate(cell: XlsxCell?, date1904: Boolean, label: String): ImportedDate {
        if (cell == null) return ImportedDate("", null, error = "Date de $label manquante.")
        val n = cell.number
        if (n != null) {
            return serialToDay(n, date1904)?.let { ImportedDate(formatDay(it), it) }
                ?: ImportedDate(cell.text, null, error = "Valeur « ${cell.text} » non reconnue comme une date.")
        }
        return parseDateText(cell.text)
    }

    /** Numéro de série Excel → jour (epoch day). */
    fun serialToDay(serial: Double, date1904: Boolean): Long? {
        if (serial.isNaN() || serial < 1 || serial > 2958465) return null
        val whole = kotlin.math.floor(serial).toLong()
        val base = if (date1904) LocalDate.of(1904, 1, 1) else LocalDate.of(1899, 12, 30)
        return base.toEpochDay() + whole
    }

    private val NUMERIC_DMY = Regex("""^\s*(\d{1,2})\s*[/.\-]\s*(\d{1,2})\s*[/.\-]\s*(\d{2}|\d{4})\s*$""")
    private val ISO = Regex("""^\s*(\d{4})-(\d{1,2})-(\d{1,2})(?:[T ].*)?$""")

    /** Interprète une date saisie sous forme de texte (format français jour/mois/année). */
    fun parseDateText(raw: String): ImportedDate {
        val text = raw.trim()
        ISO.matchEntire(text)?.let { m ->
            val (y, mo, d) = m.destructured
            return build(raw, y.toInt(), mo.toInt(), d.toInt(), null)
        }
        NUMERIC_DMY.matchEntire(text)?.let { m ->
            val (d, mo, yRaw) = m.destructured
            val y = if (yRaw.length == 2) 2000 + yRaw.toInt() else yRaw.toInt()
            val warn = if (yRaw.length == 2) "Année « $yRaw » interprétée comme $y." else null
            return build(raw, y, mo.toInt(), d.toInt(), warn)
        }
        return ImportedDate(raw, null, error = "« $raw » n'est pas une date reconnue.")
    }

    private fun build(raw: String, y: Int, m: Int, d: Int, warning: String?): ImportedDate {
        if (m !in 1..12) return ImportedDate(raw, null, error = "La date « $raw » n'existe pas (mois $m invalide).")
        return try {
            val day = LocalDate.of(y, m, d).toEpochDay()
            ImportedDate(raw, day, warning = listOfNotNull("Date saisie en texte « $raw », interprétée comme ${formatDay(day)}.", warning).joinToString(" "))
        } catch (_: DateTimeException) {
            val monthName = Month.of(m).getDisplayName(TextStyle.FULL, Locale.FRENCH)
            val len = Month.of(m).length(LocalDate.of(y, 1, 1).isLeapYear)
            ImportedDate(raw, null, error = "La date « $raw » n'existe pas : $monthName ne compte que $len jours. Choisissez la date correcte.")
        }
    }

    fun formatDay(day: Long): String = LocalDate.ofEpochDay(day).let { "%02d/%02d/%04d".format(it.dayOfMonth, it.monthValue, it.year) }

    // ------------------------------------------------------------------ Heuristiques

    private fun isHeaderRow(row: Map<Int, XlsxCell>): Boolean {
        val texts = row.filterKeys { it in 2..8 }.values.map { it.text.fold() }
        return texts.any { it.startsWith("debut") || it.contains("date de debut") } &&
            texts.any { it == "fin" || it.startsWith("fin ") || it.contains("date de fin") || it.startsWith("fin") }
    }

    private val INSTRUCTION_HINTS = listOf(
        "inserer", "insert ", "ajoutez", "ajouter de nouvelles", "au-dessus de celle-ci", "au dessus de celle-ci",
        "cette ligne", "ne pas supprimer", "faites defiler", "commencez", "saisissez", "entrez ",
    )

    private fun isInstruction(title: String): Boolean {
        val f = title.fold()
        return INSTRUCTION_HINTS.any { f.contains(it) } || title.length > 160
    }

    fun String.fold(): String = Normalizer.normalize(this.lowercase(Locale.FRENCH), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").trim()

    private fun String.normalizeSpaces(): String = replace(' ', ' ').replace(Regex("\\s+"), " ").trim()

    /** Clé de comparaison pour éviter les doublons lors d'importations répétées. */
    fun key(s: String): String = s.normalizeSpaces().fold()
}
