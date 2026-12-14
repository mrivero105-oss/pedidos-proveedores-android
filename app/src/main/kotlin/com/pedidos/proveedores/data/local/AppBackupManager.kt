package com.pedidos.proveedores.data.local

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupSummary(
  val databaseBytes: Long,
  val mediaFilesCount: Int,
  val totalBytes: Long,
)

/**
 * Exporta y restaura un respaldo completo en un único archivo `.zip` (SQLite + fotos + catálogos).
 * Por seguridad, nunca incluye claves API de Gemini ni Supabase dentro del archivo exportado.
 */
class AppBackupManager(
  private val context: Context,
  private val dbHelper: PedidosDbHelper,
) {

  suspend fun exportBackupToUri(targetUri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
    runCatching {
      // Volcar WAL antes de copiar el archivo principal de SQLite
      runCatching {
        dbHelper.writableDatabase.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { it.moveToFirst() }
      }

      val dbFile = context.getDatabasePath(PedidosDbHelper.DATABASE_NAME)
      require(dbFile.exists() && dbFile.length() > 0L) {
        "No se encontró la base de datos local para respaldar."
      }

      var mediaCount = 0
      var totalBytes = 0L

      context.contentResolver.openOutputStream(targetUri)?.use { rawOut ->
        ZipOutputStream(BufferedOutputStream(rawOut)).use { zos ->
          // 1. Base de datos SQLite principal
          val dbBytes = writeFileToZip(zos, dbFile, DB_ZIP_ENTRY)
          totalBytes += dbBytes

          // 2. Catálogos y miniaturas locales (catalogos/)
          val catalogosDir = File(context.filesDir, "catalogos")
          if (catalogosDir.exists() && catalogosDir.isDirectory) {
            val basePrefix = catalogosDir.canonicalPath
            catalogosDir.walkTopDown()
              .filter { it.isFile && it.length() > 0L && !it.name.endsWith(".tmp") }
              .forEach { file ->
                val rel = file.canonicalPath.removePrefix(basePrefix).replace('\\', '/').removePrefix("/")
                if (rel.isNotBlank()) {
                  totalBytes += writeFileToZip(zos, file, "$FILES_ZIP_PREFIX$rel")
                  mediaCount++
                }
              }
          }

          // 3. Manifiesto descriptivo sin secretos
          val manifest = """{"app":"Isaac Orders","schemaVersion":${PedidosDbHelper.DATABASE_VERSION},"exportedAt":${System.currentTimeMillis()},"mediaFiles":$mediaCount}"""
          zos.putNextEntry(ZipEntry("manifest.json"))
          zos.write(manifest.toByteArray(Charsets.UTF_8))
          zos.closeEntry()
        }
      } ?: error("No se pudo abrir el destino para guardar el archivo de respaldo.")

      BackupSummary(
        databaseBytes = dbFile.length(),
        mediaFilesCount = mediaCount,
        totalBytes = totalBytes,
      )
    }
  }

  suspend fun restoreBackupFromUri(sourceUri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
    runCatching {
      val stagingDir = File(context.cacheDir, "restore_staging_${System.currentTimeMillis()}").apply { mkdirs() }
      val stagingDb = File(stagingDir, "restored.db")
      val stagingCatalogs = File(stagingDir, "catalogos").apply { mkdirs() }

      var mediaCount = 0
      var totalBytes = 0L
      var foundDb = false

      try {
        context.contentResolver.openInputStream(sourceUri)?.use { rawIn ->
          ZipInputStream(BufferedInputStream(rawIn)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
              if (!entry.isDirectory) {
                val cleanName = entry.name.replace('\\', '/').removePrefix("/")
                when {
                  cleanName == DB_ZIP_ENTRY -> {
                    totalBytes += copyBoundedToFile(zis, stagingDb, MAX_SINGLE_ENTRY_BYTES)
                    foundDb = true
                  }
                  cleanName.startsWith(FILES_ZIP_PREFIX) -> {
                    val rel = cleanName.removePrefix(FILES_ZIP_PREFIX)
                    if (rel.isNotBlank() && !rel.contains("..")) {
                      val dest = File(stagingCatalogs, rel)
                      val canonicalBase = stagingCatalogs.canonicalPath
                      if (dest.canonicalPath.startsWith(canonicalBase + File.separator)) {
                        dest.parentFile?.mkdirs()
                        totalBytes += copyBoundedToFile(zis, dest, MAX_SINGLE_ENTRY_BYTES)
                        mediaCount++
                      }
                    }
                  }
                }
              }
              zis.closeEntry()
              entry = zis.nextEntry
            }
          }
        } ?: error("No se pudo abrir el archivo de respaldo seleccionado.")

        require(foundDb && isValidSqliteFile(stagingDb)) {
          "El archivo seleccionado no es un respaldo válido de Isaac Orders."
        }

        // Cerrar SQLite antes de reemplazar el archivo principal y limpiar journals WAL/SHM
        dbHelper.close()
        val dbFile = context.getDatabasePath(PedidosDbHelper.DATABASE_NAME)
        dbFile.parentFile?.mkdirs()
        File("${dbFile.absolutePath}-wal").delete()
        File("${dbFile.absolutePath}-shm").delete()
        File("${dbFile.absolutePath}-journal").delete()

        stagingDb.copyTo(dbFile, overwrite = true)

        // Reemplazar carpeta de catálogos/fotos solo si el backup traía archivos
        if (mediaCount > 0) {
          val targetCatalogs = File(context.filesDir, "catalogos")
          targetCatalogs.deleteRecursively()
          stagingCatalogs.copyRecursively(targetCatalogs, overwrite = true)
        }

        BackupSummary(
          databaseBytes = dbFile.length(),
          mediaFilesCount = mediaCount,
          totalBytes = totalBytes,
        )
      } finally {
        runCatching { stagingDir.deleteRecursively() }
      }
    }
  }

  private fun writeFileToZip(zos: ZipOutputStream, file: File, entryName: String): Long {
    zos.putNextEntry(ZipEntry(entryName))
    var written = 0L
    FileInputStream(file).use { fis ->
      val buf = ByteArray(16 * 1024)
      while (true) {
        val r = fis.read(buf)
        if (r == -1) break
        zos.write(buf, 0, r)
        written += r
      }
    }
    zos.closeEntry()
    return written
  }

  private fun copyBoundedToFile(input: ZipInputStream, dest: File, maxBytes: Long): Long {
    var written = 0L
    FileOutputStream(dest).use { fos ->
      val buf = ByteArray(16 * 1024)
      while (true) {
        val r = input.read(buf)
        if (r == -1) break
        written += r
        if (written > maxBytes) error("Archivo demasiado grande dentro del respaldo.")
        fos.write(buf, 0, r)
      }
    }
    return written
  }

  companion object {
    private const val DB_ZIP_ENTRY = "db/pedidos_proveedores.db"
    private const val FILES_ZIP_PREFIX = "files/catalogos/"
    private const val MAX_SINGLE_ENTRY_BYTES = 120L * 1024L * 1024L

    internal fun isValidSqliteFile(file: File): Boolean {
      if (!file.exists() || file.length() < 16L) return false
      val header = ByteArray(16)
      FileInputStream(file).use { fis ->
        if (fis.read(header) < 16) return false
      }
      return String(header, Charsets.US_ASCII) == "SQLite format 3\u0000"
    }
  }
}
