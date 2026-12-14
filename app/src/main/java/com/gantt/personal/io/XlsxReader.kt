package com.gantt.personal.io

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Lecteur XLSX minimal et autonome (aucune dépendance lourde de type Apache POI).
 * Il lit les valeurs des cellules (texte, nombres, valeurs en cache des formules),
 * jamais leur mise en forme.
 */
class XlsxWorkbook(
    val sheetNames: List<String>,
    val date1904: Boolean,
    private val sheets: Map<String, () -> XlsxSheet>,
) {
    fun sheet(name: String): XlsxSheet? = sheets[name]?.invoke()

    /** Recherche tolérante (casse, espaces). */
    fun sheetLike(name: String): XlsxSheet? {
        val key = sheetNames.firstOrNull { it.equals(name, true) }
            ?: sheetNames.firstOrNull { it.replace(" ", "").equals(name.replace(" ", ""), true) }
        return key?.let { sheet(it) }
    }
}

data class XlsxCell(
    /** Valeur textuelle brute (texte partagé résolu, ou nombre sous forme de chaîne). */
    val text: String,
    val isNumber: Boolean,
    val isDateStyled: Boolean,
) {
    val number: Double? get() = if (isNumber) text.toDoubleOrNull() else null
}

class XlsxSheet(val name: String, private val rows: Map<Int, Map<Int, XlsxCell>>) {
    val rowNumbers: List<Int> get() = rows.keys.sorted()
    fun cell(row: Int, col: Int): XlsxCell? = rows[row]?.get(col)
    fun row(row: Int): Map<Int, XlsxCell> = rows[row].orEmpty()
}

class XlsxFormatException(message: String) : Exception(message)

object XlsxReader {
    private const val MAX_ENTRY_BYTES = 40L * 1024 * 1024

    fun read(input: InputStream): XlsxWorkbook {
        val entries = HashMap<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val n = e.name.trimStart('/')
                if (!e.isDirectory && (n.startsWith("xl/") || n == "[Content_Types].xml")) {
                    val bytes = zip.readBytesLimited(MAX_ENTRY_BYTES)
                    entries[n] = bytes
                }
            }
        }
        val wbBytes = entries["xl/workbook.xml"] ?: throw XlsxFormatException("Ce fichier n'est pas un classeur Excel (.xlsx) valide.")
        val wb = parse(wbBytes)
        val date1904 = wb.elements("workbookPr").firstOrNull()?.attr("date1904")?.let { it == "1" || it.equals("true", true) } ?: false

        val rels = entries["xl/_rels/workbook.xml.rels"]?.let { parse(it) }
        val relTargets = rels?.elements("Relationship")?.associate { it.attr("Id") to it.attr("Target") }.orEmpty()

        val shared = entries["xl/sharedStrings.xml"]?.let { readSharedStrings(it) } ?: emptyList()
        val dateStyles = entries["xl/styles.xml"]?.let { readDateStyles(it) } ?: emptySet()

        val names = ArrayList<String>()
        val loaders = LinkedHashMap<String, () -> XlsxSheet>()
        wb.elements("sheet").forEachIndexed { idx, s ->
            val name = s.attr("name")
            val rid = s.attrNs("id")
            var target = relTargets[rid] ?: "worksheets/sheet${idx + 1}.xml"
            target = target.removePrefix("/")
            val path = if (target.startsWith("xl/")) target else "xl/$target"
            names += name
            loaders[name] = {
                val bytes = entries[path] ?: throw XlsxFormatException("Feuille « $name » introuvable dans le fichier.")
                readSheet(name, bytes, shared, dateStyles)
            }
        }
        return XlsxWorkbook(names, date1904, loaders)
    }

    private fun ZipInputStream.readBytesLimited(limit: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = read(buf)
            if (n < 0) break
            total += n
            if (total > limit) throw XlsxFormatException("Fichier trop volumineux.")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun parse(bytes: ByteArray): Element {
        val f = DocumentBuilderFactory.newInstance()
        f.isNamespaceAware = true
        runCatching { f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { f.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { f.isExpandEntityReferences = false }
        return f.newDocumentBuilder().parse(ByteArrayInputStream(bytes)).documentElement
    }

    private fun readSharedStrings(bytes: ByteArray): List<String> {
        val root = parse(bytes)
        return root.childElements("si").map { si -> textOf(si) }
    }

    /** Texte d'un élément <si> ou <is> : concatène les <t>, ignore les annotations phonétiques <rPh>. */
    private fun textOf(e: Element): String {
        val sb = StringBuilder()
        fun walk(n: Node) {
            var c = n.firstChild
            while (c != null) {
                if (c is Element) {
                    when (c.localNameSafe()) {
                        "t" -> sb.append(c.textContent)
                        "rPh", "phoneticPr" -> Unit
                        else -> walk(c)
                    }
                }
                c = c.nextSibling
            }
        }
        walk(e)
        return sb.toString()
    }

    private val BUILTIN_DATE_FORMATS = (14..22).toSet() + (27..36).toSet() + (45..47).toSet() + (50..58).toSet()

    private fun readDateStyles(bytes: ByteArray): Set<Int> {
        val root = parse(bytes)
        val custom = root.elements("numFmt").associate { it.attr("numFmtId").toIntOrNull() to it.attr("formatCode") }
        val xfsParent = root.elements("cellXfs").firstOrNull() ?: return emptySet()
        val result = HashSet<Int>()
        xfsParent.childElements("xf").forEachIndexed { idx, xf ->
            val id = xf.attr("numFmtId").toIntOrNull() ?: 0
            val isDate = id in BUILTIN_DATE_FORMATS || custom[id]?.let { looksLikeDateFormat(it) } == true
            if (isDate) result += idx
        }
        return result
    }

    internal fun looksLikeDateFormat(code: String): Boolean {
        val cleaned = code.replace(Regex("\"[^\"]*\""), "").replace(Regex("\\[[^]]*]"), "").lowercase()
        return cleaned.contains('d') || cleaned.contains('y') || (cleaned.contains('m') && !cleaned.contains('0'))
    }

    private fun readSheet(name: String, bytes: ByteArray, shared: List<String>, dateStyles: Set<Int>): XlsxSheet {
        val root = parse(bytes)
        val rows = HashMap<Int, HashMap<Int, XlsxCell>>()
        var implicitRow = 0
        for (rowEl in root.elements("row")) {
            val rNum = rowEl.attr("r").toIntOrNull() ?: (implicitRow + 1)
            implicitRow = rNum
            var implicitCol = 0
            val cells = HashMap<Int, XlsxCell>()
            for (c in rowEl.childElements("c")) {
                val ref = c.attr("r")
                val col = if (ref.isNotEmpty()) columnIndex(ref) else implicitCol + 1
                implicitCol = col
                val t = c.attr("t")
                val style = c.attr("s").toIntOrNull() ?: 0
                val v = c.childElements("v").firstOrNull()?.textContent
                val cell = when (t) {
                    "s" -> v?.trim()?.toIntOrNull()?.let { shared.getOrNull(it) }?.let { XlsxCell(it, false, false) }
                    "inlineStr" -> c.childElements("is").firstOrNull()?.let { XlsxCell(textOf(it), false, false) }
                    "str" -> v?.let { XlsxCell(it, false, false) }
                    "b" -> v?.let { XlsxCell(if (it == "1") "VRAI" else "FAUX", false, false) }
                    "e" -> null
                    "d" -> v?.let { XlsxCell(it, false, true) }
                    else -> v?.let { XlsxCell(it.trim(), true, style in dateStyles) }
                }
                if (cell != null && cell.text.isNotEmpty()) cells[col] = cell
            }
            if (cells.isNotEmpty()) rows[rNum] = cells
        }
        return XlsxSheet(name, rows)
    }

    /** « B12 » → 2 ; « AA3 » → 27. */
    fun columnIndex(ref: String): Int {
        var n = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') n = n * 26 + (ch - 'A' + 1)
            else if (ch in 'a'..'z') n = n * 26 + (ch - 'a' + 1)
            else break
        }
        return n
    }

    // --- utilitaires DOM -----------------------------------------------------
    private fun Node.localNameSafe(): String = (localName ?: nodeName).substringAfter(':')

    private fun Element.elements(local: String): List<Element> {
        val out = ArrayList<Element>()
        fun walk(n: Node) {
            var c = n.firstChild
            while (c != null) {
                if (c is Element) {
                    if (c.localNameSafe() == local) out += c
                    walk(c)
                }
                c = c.nextSibling
            }
        }
        walk(this)
        return out
    }

    private fun Element.childElements(local: String): List<Element> {
        val out = ArrayList<Element>()
        var c = firstChild
        while (c != null) {
            if (c is Element && c.localNameSafe() == local) out += c
            c = c.nextSibling
        }
        return out
    }

    private fun Element.attr(name: String): String = getAttribute(name) ?: ""

    /** Attribut r:id (espace de noms des relations), quel que soit le préfixe. */
    private fun Element.attrNs(local: String): String {
        val attrs = attributes
        for (i in 0 until attrs.length) {
            val a = attrs.item(i)
            val ln = (a.localName ?: a.nodeName).substringAfter(':')
            if (ln == local && (a.nodeName.contains(':'))) return a.nodeValue
        }
        return getAttribute(local) ?: ""
    }
}
