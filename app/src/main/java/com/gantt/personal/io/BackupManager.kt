package com.gantt.personal.io

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.gantt.personal.BuildConfig
import com.gantt.personal.data.repo.FullData
import com.gantt.personal.data.repo.PlanningRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class BackupInfo(val file: File, val label: String, val timestamp: Long, val sizeBytes: Long)

data class ExportCheck(val bytes: Int, val groups: Int, val tasks: Int, val annotations: Int)

/**
 * Sauvegardes locales de sécurité, exportations et restaurations.
 * Toutes les opérations s'exécutent hors du fil principal.
 */
class BackupManager(private val context: Context, private val repo: PlanningRepository) {
    private val dir: File get() = File(context.filesDir, "backups").apply { mkdirs() }
    private val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
    private val fileStamp = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    // ------------------------------------------------------------ Sauvegardes de sécurité

    /** Crée une sauvegarde locale de sécurité (avant import, restauration, suppression de groupe...). */
    suspend fun safetyBackup(reason: String): File? = withContext(Dispatchers.IO) {
        val data = repo.exportAll()
        if (data.groups.isEmpty() && data.tasks.isEmpty()) return@withContext null
        val f = File(dir, "auto-${LocalDateTime.now().format(stamp)}-${reason.filter { it.isLetterOrDigit() || it == '-' }}.json")
        writeAtomically(f, BackupCodec.encode(data, BuildConfig.VERSION_NAME).toByteArray())
        prune()
        f
    }

    /** Sauvegarde quotidienne automatique (au plus une par jour). */
    suspend fun dailyBackupIfNeeded() = withContext(Dispatchers.IO) {
        val last = list().firstOrNull { it.file.name.contains("-quotidienne") }
        if (last == null || System.currentTimeMillis() - last.timestamp > 20 * 3600 * 1000L) safetyBackup("quotidienne")
    }

    fun list(): List<BackupInfo> = (dir.listFiles { f -> f.extension == "json" } ?: emptyArray())
        .sortedByDescending { it.lastModified() }
        .map { BackupInfo(it, labelOf(it.name), it.lastModified(), it.length()) }

    private fun labelOf(name: String): String = when {
        name.contains("avant-import") -> "Avant importation"
        name.contains("avant-restauration") -> "Avant restauration"
        name.contains("avant-suppression") -> "Avant suppression"
        name.contains("quotidienne") -> "Sauvegarde quotidienne"
        else -> "Sauvegarde"
    }

    private fun prune(keep: Int = 20) {
        list().drop(keep).forEach { it.file.delete() }
    }

    private fun writeAtomically(target: File, bytes: ByteArray) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.outputStream().use { it.write(bytes); it.fd.sync() }
        if (!tmp.renameTo(target)) {
            target.delete(); tmp.renameTo(target)
        }
    }

    // ------------------------------------------------------------ Exportations

    suspend fun buildJson(): ByteArray = withContext(Dispatchers.IO) {
        BackupCodec.encode(repo.exportAll(), BuildConfig.VERSION_NAME).toByteArray()
    }

    suspend fun buildXlsx(): ByteArray = withContext(Dispatchers.IO) {
        val out = ByteArrayOutputStream()
        PlanningXlsx.write(repo.exportAll(), out)
        out.toByteArray()
    }

    /** Vérifie concrètement qu'un export JSON est valide, non vide et réimportable. */
    fun verifyJson(bytes: ByteArray): ExportCheck {
        require(bytes.isNotEmpty()) { "Fichier vide" }
        val d = BackupCodec.decode(String(bytes))
        return ExportCheck(bytes.size, d.groups.size, d.tasks.size, d.annotations.size)
    }

    /** Vérifie qu'un export XLSX se relit correctement. */
    fun verifyXlsx(bytes: ByteArray): ExportCheck {
        require(bytes.isNotEmpty()) { "Fichier vide" }
        val wb = XlsxReader.read(ByteArrayInputStream(bytes))
        val p = PlanningXlsx.parseExport(wb) ?: error("Feuille « Tâches » illisible")
        val ann = wb.sheetLike("Annotations")?.rowNumbers?.count { it > 1 } ?: 0
        return ExportCheck(bytes.size, p.groups.size, p.taskCount, ann)
    }

    suspend fun writeToUri(uri: Uri, bytes: ByteArray) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes); it.flush() }
            ?: error("Impossible d'écrire le fichier")
        // Relecture de contrôle.
        val back = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        check(back != null && back.contentEquals(bytes)) { "Le fichier écrit ne correspond pas aux données exportées" }
    }

    /** Prépare un fichier partageable (cache/exports) et renvoie son URI FileProvider. */
    suspend fun shareable(name: String, bytes: ByteArray): Uri = withContext(Dispatchers.IO) {
        val d = File(context.cacheDir, "exports").apply { mkdirs() }
        d.listFiles()?.forEach { it.delete() }
        val f = File(d, name)
        f.writeBytes(bytes)
        FileProvider.getUriForFile(context, "${context.packageName}.files", f)
    }

    fun suggestedName(ext: String): String = "gantt-sauvegarde-${java.time.LocalDate.now().format(fileStamp)}.$ext"

    // ------------------------------------------------------------ Restauration

    suspend fun readUri(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Fichier illisible")
    }

    suspend fun decodeBackup(bytes: ByteArray): FullData = withContext(Dispatchers.Default) { BackupCodec.decode(String(bytes)) }

    /** Restaure une sauvegarde après avoir créé une sauvegarde de sécurité de l'état actuel. */
    suspend fun restore(data: FullData) = withContext(Dispatchers.IO) {
        safetyBackup("avant-restauration")
        repo.replaceAll(data)
    }

    suspend fun restoreLocal(info: BackupInfo) = restore(decodeBackup(info.file.readBytes()))

    suspend fun readXlsxPreview(bytes: ByteArray): ImportPreview = withContext(Dispatchers.Default) {
        val wb = XlsxReader.read(ByteArrayInputStream(bytes))
        PlanningXlsx.parseExport(wb) ?: ExcelPlanningParser.parse(wb)
    }
}
