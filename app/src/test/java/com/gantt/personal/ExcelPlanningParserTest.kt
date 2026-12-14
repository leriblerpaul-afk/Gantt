package com.gantt.personal

import com.gantt.personal.XlsxTestFiles.N
import com.gantt.personal.XlsxTestFiles.S
import com.gantt.personal.XlsxTestFiles.serial
import com.gantt.personal.io.ExcelPlanningParser
import com.gantt.personal.io.XlsxReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.time.LocalDate

/** Reproduit la structure de la feuille « PlanningProjet » avec des données fictives. */
class ExcelPlanningParserTest {
    private fun day(iso: String) = LocalDate.parse(iso).toEpochDay()

    private fun sampleWorkbook(): ByteArray = XlsxTestFiles.build(
        "PlanningProjet",
        mapOf(
            1 to mapOf("A" to S("Instructions pour lecteur d'écran : ce modèle..."), "B" to S("Planning prévisionnel")),
            2 to mapOf("B" to S("Nom de la société")),
            4 to mapOf("B" to S("Début du projet :"), "C" to N(serial("2026-09-01"), true)),
            6 to mapOf("B" to S("TÂCHE"), "C" to S("PROGRESSION"), "D" to S("DÉBUT"), "E" to S("FIN"), "G" to S("JOURS"), "I" to N(46266.0, true)),
            7 to mapOf("B" to S("Projet fictif Alpha")),
            8 to mapOf("B" to S("Diagnostic initial"), "C" to N(0.4), "D" to N(serial("2026-12-07"), true), "E" to N(serial("2027-03-01"), true), "G" to N(84.0)),
            9 to mapOf("B" to S("Rédaction rapport phase 2 (plan d'actions)"), "C" to N(0.0), "D" to N(serial("2027-06-01"), true), "E" to S("31/9/27"), "G" to S("#VALEUR!")),
            10 to mapOf("B" to S("Réunion de lancement"), "C" to N(1.0), "D" to N(serial("2026-10-05"), true), "E" to N(serial("2026-10-05"), true)),
            12 to mapOf("B" to S("Projet fictif Bêta")),
            13 to mapOf("B" to S("Inventaire terrain"), "C" to N(0.25), "D" to S("15/01/2027"), "E" to N(serial("2027-04-30"), true)),
            14 to mapOf("B" to S("Concertation"), "C" to S("50%"), "D" to N(serial("2027-02-01"), true), "E" to N(serial("2027-05-15"), true)),
            16 to mapOf("B" to S("Insérer de nouvelles lignes au-dessus de celle-ci")),
            18 to mapOf("B" to S("Titre orphelin sans tâche")),
        ),
    )

    @Test fun parsesGroupsTasksAndOrder() {
        val p = ExcelPlanningParser.parse(XlsxReader.read(ByteArrayInputStream(sampleWorkbook())))
        assertEquals("PlanningProjet", p.sheetName)
        assertEquals(listOf("Projet fictif Alpha", "Projet fictif Bêta"), p.groups.map { it.name })
        assertEquals(listOf("Diagnostic initial", "Rédaction rapport phase 2 (plan d'actions)", "Réunion de lancement"), p.groups[0].tasks.map { it.title })
        assertEquals(5, p.taskCount)
    }

    @Test fun decimalPercentagesAreConverted() {
        val p = ExcelPlanningParser.parse(XlsxReader.read(ByteArrayInputStream(sampleWorkbook())))
        val all = p.groups.flatMap { it.tasks }.associateBy { it.title }
        assertEquals(40, all["Diagnostic initial"]!!.progress) // 0,4 = 40 %, pas 0,4 %
        assertEquals(100, all["Réunion de lancement"]!!.progress)
        assertEquals(25, all["Inventaire terrain"]!!.progress)
        assertEquals(50, all["Concertation"]!!.progress)
    }

    @Test fun datesFromSerialsAndText() {
        val p = ExcelPlanningParser.parse(XlsxReader.read(ByteArrayInputStream(sampleWorkbook())))
        val all = p.groups.flatMap { it.tasks }.associateBy { it.title }
        assertEquals(day("2026-12-07"), all["Diagnostic initial"]!!.start.day)
        assertEquals(day("2027-03-01"), all["Diagnostic initial"]!!.end.day)
        assertEquals(day("2027-01-15"), all["Inventaire terrain"]!!.start.day)
        assertNotNull(all["Inventaire terrain"]!!.start.warning)
    }

    @Test fun invalidDateIsFlaggedNotGuessed() {
        val p = ExcelPlanningParser.parse(XlsxReader.read(ByteArrayInputStream(sampleWorkbook())))
        val t = p.groups.flatMap { it.tasks }.first { it.title.startsWith("Rédaction rapport phase 2") }
        assertNull("Aucune date ne doit être choisie arbitrairement", t.end.day)
        assertTrue(t.end.error!!.contains("31/9/27"))
        assertTrue(t.end.error!!.contains("30 jours"))
        assertEquals(1, p.errorCount)
    }

    @Test fun instructionsTitlesAndTechnicalRowsAreIgnored() {
        val p = ExcelPlanningParser.parse(XlsxReader.read(ByteArrayInputStream(sampleWorkbook())))
        val ignored = p.ignored.map { it.text }
        assertTrue(ignored.any { it.startsWith("Insérer") })
        assertTrue(ignored.contains("Titre orphelin sans tâche"))
        assertTrue(p.groups.none { it.name.contains("Début du projet") || it.name == "TÂCHE" })
    }

    @Test fun textDateParsing() {
        assertEquals(day("2027-09-30"), ExcelPlanningParser.parseDateText("30/9/27").day)
        assertEquals(day("2028-02-29"), ExcelPlanningParser.parseDateText("29/02/2028").day)
        assertNull(ExcelPlanningParser.parseDateText("29/02/2027").day)
        assertNull(ExcelPlanningParser.parseDateText("12/13/2027").day)
        assertEquals(day("2027-03-05"), ExcelPlanningParser.parseDateText("2027-03-05").day)
        assertNull(ExcelPlanningParser.parseDateText("bientôt").day)
    }

    @Test fun excelSerials() {
        assertEquals(day("2026-12-14"), ExcelPlanningParser.serialToDay(serial("2026-12-14"), false))
        assertEquals(day("1904-01-02"), ExcelPlanningParser.serialToDay(1.0, true))
    }

    @Test fun duplicateKeyIgnoresCaseAccentsAndSpaces() {
        assertEquals(ExcelPlanningParser.key("Réunion  de lancement "), ExcelPlanningParser.key("reunion de LANCEMENT"))
    }
}
