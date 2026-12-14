package com.gantt.personal

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Fabrique de petits classeurs XLSX « à la manière d'Excel » (chaînes partagées, dates en
 * numéros de série, pourcentages décimaux). Données entièrement fictives.
 */
object XlsxTestFiles {
    sealed interface V
    data class S(val text: String) : V
    data class N(val value: Double, val dateStyle: Boolean = false) : V

    fun build(sheetName: String, rows: Map<Int, Map<String, V>>, extraSheets: List<String> = emptyList()): ByteArray {
        val shared = ArrayList<String>()
        fun si(t: String): Int = shared.indexOf(t).takeIf { it >= 0 } ?: run { shared += t; shared.size - 1 }
        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            for ((r, cells) in rows.toSortedMap()) {
                append("""<row r="$r">""")
                for ((col, v) in cells.toSortedMap()) {
                    when (v) {
                        is S -> append("""<c r="$col$r" t="s"><v>${si(v.text)}</v></c>""")
                        is N -> append("""<c r="$col$r"${if (v.dateStyle) " s=\"1\"" else ""}><v>${v.value}</v></c>""")
                    }
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }
        val names = extraSheets + sheetName
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            fun put(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            put("[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"/>""")
            put("xl/workbook.xml", buildString {
                append("""<?xml version="1.0" encoding="UTF-8"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><workbookPr/><sheets>""")
                names.forEachIndexed { i, n -> append("""<sheet name="$n" sheetId="${i + 1}" r:id="rId${i + 1}"/>""") }
                append("</sheets></workbook>")
            })
            put("xl/_rels/workbook.xml.rels", buildString {
                append("""<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
                names.forEachIndexed { i, _ -> append("""<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>""") }
                append("</Relationships>")
            })
            put("xl/styles.xml", """<?xml version="1.0" encoding="UTF-8"?><styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><cellXfs count="2"><xf numFmtId="0"/><xf numFmtId="14" applyNumberFormat="1"/></cellXfs></styleSheet>""")
            names.forEachIndexed { i, n ->
                put("xl/worksheets/sheet${i + 1}.xml", if (n == sheetName) sheetXml else """<?xml version="1.0"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData/></worksheet>""")
            }
            put("xl/sharedStrings.xml", buildString {
                append("""<?xml version="1.0" encoding="UTF-8"?><sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
                shared.forEach { append("<si><t>${it.replace("&", "&amp;").replace("<", "&lt;")}</t></si>") }
                append("</sst>")
            })
        }
        return out.toByteArray()
    }

    /** Numéro de série Excel d'une date ISO. */
    fun serial(iso: String): Double = (java.time.LocalDate.parse(iso).toEpochDay() - java.time.LocalDate.of(1899, 12, 30).toEpochDay()).toDouble()
}
