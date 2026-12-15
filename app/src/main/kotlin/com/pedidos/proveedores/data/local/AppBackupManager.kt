package com.pedidos.proveedores.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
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
 * Exporta y restaura un respaldo completo en un único archivo `.zip` (SQLite + fotos + catálogos
 * + perfil de negocio + configuración de compras, sin secretos).
 * Usa exclusión mutua (`dbMutex`), verificación `PRAGMA quick_check` + `user_version` y rollback
 * atómico `.bak` para evitar corrupción o pérdida de datos si falla la E/S.
 */
class AppBackupManager(
  private val context: Context,
  private val dbHelper: PedidosDbHelper,
  private val dbMutex: Mutex = Mutex(),
  private val businessProfileStore: BusinessProfileStore? = null,
  private val pricingSettingsStore: PricingSettingsStore? = null,
) {

  suspend fun exportBackupToUri(targetUri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
    dbMutex.withLock {
      try {
        // Volcar y truncar WAL bajo exclusión mutua para exportar un snapshot consistente
        runCatching {
          dbHelper.writableDatabase.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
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

            // 2. Catálogos, logos y miniaturas locales (catalogos/)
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

            // 3. Configuración no sensible (perfil del negocio + ajustes de compras)
            businessProfileStore?.profile?.value?.let { bp ->
              val bpJson = JSONObject().apply {
                put("nombreNegocio", bp.nombreNegocio)
                put("rif", bp.rif)
                put("direccion", bp.direccion)
                put("telefono", bp.telefono)
              }.toString()
              totalBytes += writeStringToZip(zos, bpJson, BUSINESS_PROFILE_ZIP_ENTRY)
            }
            pricingSettingsStore?.settings?.value?.let { ps ->
              val psJson = JSONObject().apply {
                put("tasaBsPorUsd", ps.tasaBsPorUsd)
                put("tasaSourceLabel", ps.tasaSourceLabel)
                put("defaultIvaPercent", ps.defaultIvaPercent)
                put("minOptimalSavingsPercent", ps.minOptimalSavingsPercent)
              }.toString()
              totalBytes += writeStringToZip(zos, psJson, PRICING_SETTINGS_ZIP_ENTRY)
            }

            // 4. Manifiesto descriptivo sin secretos
            val manifest = JSONObject().apply {
              put("app", "Isaac Orders")
              put("schemaVersion", PedidosDbHelper.DATABASE_VERSION)
              put("exportedAt", System.currentTimeMillis())
              put("mediaFiles", mediaCount)
            }.toString()
            writeStringToZip(zos, manifest, "manifest.json")
          }
        } ?: error("No se pudo abrir el destino para guardar el archivo de respaldo.")

        Result.success(
          BackupSummary(
            databaseBytes = dbFile.length(),
            mediaFilesCount = mediaCount,
            totalBytes = totalBytes,
          )
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Throwable) {
        Result.failure(e)
      }
    }
  }

  suspend fun restoreBackupFromUri(sourceUri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
    dbMutex.withLock {
      val stagingDir = File(context.cacheDir, "restore_staging_${System.currentTimeMillis()}").apply { mkdirs() }
      val stagingDb = File(stagingDir, "restored.db")
      val stagingCatalogs = File(stagingDir, "catalogos").apply { mkdirs() }
      var stagedBusinessProfileJson: String? = null
      var stagedPricingSettingsJson: String? = null

      var mediaCount = 0
      var entryCount = 0
      var totalBytes = 0L
      var foundDb = false

      try {
        context.contentResolver.openInputStream(sourceUri)?.use { rawIn ->
          ZipInputStream(BufferedInputStream(rawIn)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
              entryCount++
              if (entryCount > MAX_RESTORE_ENTRIES) {
                error("El respaldo excede el máximo de archivos permitidos ($MAX_RESTORE_ENTRIES).")
              }
              if (!entry.isDirectory) {
                val cleanName = entry.name.replace('\\', '/').removePrefix("/")
                when {
                  cleanName == DB_ZIP_ENTRY -> {
                    val written = copyBoundedToFile(zis, stagingDb, MAX_SINGLE_ENTRY_BYTES, MAX_TOTAL_RESTORE_BYTES - totalBytes)
                    totalBytes += written
                    foundDb = true
                  }
                  cleanName == BUSINESS_PROFILE_ZIP_ENTRY -> {
                    stagedBusinessProfileJson = readBoundedUtf8(zis, MAX_CONFIG_ENTRY_BYTES)
                  }
                  cleanName == PRICING_SETTINGS_ZIP_ENTRY -> {
                    stagedPricingSettingsJson = readBoundedUtf8(zis, MAX_CONFIG_ENTRY_BYTES)
                  }
                  cleanName.startsWith(FILES_ZIP_PREFIX) -> {
                    val rel = cleanName.removePrefix(FILES_ZIP_PREFIX)
                    if (rel.isNotBlank() && !rel.contains("..")) {
                      val dest = File(stagingCatalogs, rel)
                      val canonicalBase = stagingCatalogs.canonicalPath
                      if (dest.canonicalPath.startsWith(canonicalBase + File.separator)) {
                        dest.parentFile?.mkdirs()
                        val written = copyBoundedToFile(zis, dest, MAX_SINGLE_ENTRY_BYTES, MAX_TOTAL_RESTORE_BYTES - totalBytes)
                        totalBytes += written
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
        validateStagedSqliteDatabase(stagingDb)

        // Cerrar SQLite antes del reemplazo atómico y respaldar versión actual en `.bak`
        dbHelper.close()
        val dbFile = context.getDatabasePath(PedidosDbHelper.DATABASE_NAME)
        dbFile.parentFile?.mkdirs()
        val backupDbFile = File("${dbFile.absolutePath}.restore_bak")
        val targetCatalogs = File(context.filesDir, "catalogos")
        val backupCatalogsDir = File(context.filesDir, "catalogos_restore_bak")

        var dbReplaced = false
        var catalogsMoved = false
        try {
          if (backupDbFile.exists()) backupDbFile.delete()
          if (dbFile.exists()) {
            dbFile.copyTo(backupDbFile, overwrite = true)
          }
          File("${dbFile.absolutePath}-wal").delete()
          File("${dbFile.absolutePath}-shm").delete()
          File("${dbFile.absolutePath}-journal").delete()

          stagingDb.copyTo(dbFile, overwrite = true)
          dbReplaced = true

          if (backupCatalogsDir.exists()) backupCatalogsDir.deleteRecursively()
          if (targetCatalogs.exists()) {
            if (targetCatalogs.renameTo(backupCatalogsDir)) {
              catalogsMoved = true
            } else {
              targetCatalogs.copyRecursively(backupCatalogsDir, overwrite = true)
              targetCatalogs.deleteRecursively()
              catalogsMoved = true
            }
          }

          if (mediaCount > 0) {
            stagingCatalogs.copyRecursively(targetCatalogs, overwrite = true)
          } else {
            targetCatalogs.mkdirs()
          }

          // Restaurar ajustes no sensibles si existían en el respaldo
          stagedBusinessProfileJson?.let { raw ->
            runCatching {
              val obj = JSONObject(raw)
              businessProfileStore?.save(
                nombreNegocio = obj.optString("nombreNegocio"),
                rif = obj.optString("rif"),
                direccion = obj.optString("direccion"),
                telefono = obj.optString("telefono"),
              )
            }
          }
          stagedPricingSettingsJson?.let { raw ->
            runCatching {
              val obj = JSONObject(raw)
              pricingSettingsStore?.saveSettings(
                tasaBsPorUsd = obj.optDouble("tasaBsPorUsd", 0.0),
                tasaSourceLabel = obj.optString("tasaSourceLabel"),
                defaultIvaPercent = obj.optDouble("defaultIvaPercent", 16.0),
                minOptimalSavingsPercent = obj.optDouble("minOptimalSavingsPercent", 3.0),
              )
            }
          }

          // Confirmado: eliminar respaldos temporales de rollback
          runCatching { backupDbFile.delete() }
          runCatching { backupCatalogsDir.deleteRecursively() }
        } catch (restoreErr: Throwable) {
          // Rollback atómico para nunca dejar al usuario sin sus datos previos
          if (dbReplaced && backupDbFile.exists()) {
            runCatching {
              dbHelper.close()
              File("${dbFile.absolutePath}-wal").delete()
              File("${dbFile.absolutePath}-shm").delete()
              File("${dbFile.absolutePath}-journal").delete()
              backupDbFile.copyTo(dbFile, overwrite = true)
            }
          }
          if (catalogsMoved && backupCatalogsDir.exists()) {
            runCatching {
              targetCatalogs.deleteRecursively()
              if (!backupCatalogsDir.renameTo(targetCatalogs)) {
                backupCatalogsDir.copyRecursively(targetCatalogs, overwrite = true)
                backupCatalogsDir.deleteRecursively()
              }
            }
          }
          throw restoreErr
        }

        Result.success(
          BackupSummary(
            databaseBytes = dbFile.length(),
            mediaFilesCount = mediaCount,
            totalBytes = totalBytes,
          )
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Throwable) {
        Result.failure(e)
      } finally {
        runCatching { stagingDir.deleteRecursively() }
      }
    }
  }

  private fun validateStagedSqliteDatabase(stagingDb: File) {
    val db = SQLiteDatabase.openDatabase(
      stagingDb.absolutePath,
      null,
      SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
    )
    try {
      val quickCheck = db.rawQuery("PRAGMA quick_check", null).use { c ->
        if (c.moveToFirst()) c.getString(0) else ""
      }
      require(quickCheck.equals("ok", ignoreCase = true)) {
        "La base de datos dentro del respaldo está dañada ($quickCheck)."
      }

      val version = db.rawQuery("PRAGMA user_version", null).use { c ->
        if (c.moveToFirst()) c.getInt(0) else 0
      }
      require(version in 1..PedidosDbHelper.DATABASE_VERSION) {
        if (version > PedidosDbHelper.DATABASE_VERSION) {
          "Este respaldo fue creado con una versión más nueva de Isaac Orders (esquema v$version). Actualiza la app antes de restaurarlo."
        } else {
          "El respaldo no tiene una versión de esquema válida (v$version)."
        }
      }

      val requiredTables = setOf("proveedores", "productos", "pedidos")
      val foundTables = mutableSetOf<String>()
      db.rawQuery(
        "SELECT name FROM sqlite_master WHERE type = 'table' AND name IN ('proveedores', 'productos', 'pedidos')",
        null,
      ).use { c ->
        while (c.moveToNext()) foundTables.add(c.getString(0))
      }
      require(foundTables.containsAll(requiredTables)) {
        "El respaldo no contiene las tablas principales de Isaac Orders."
      }
    } finally {
      db.close()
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

  private fun writeStringToZip(zos: ZipOutputStream, text: String, entryName: String): Long {
    val bytes = text.toByteArray(Charsets.UTF_8)
    zos.putNextEntry(ZipEntry(entryName))
    zos.write(bytes)
    zos.closeEntry()
    return bytes.size.toLong()
  }

  private fun readBoundedUtf8(input: ZipInputStream, maxBytes: Long): String {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(4096)
    var total = 0L
    while (true) {
      val r = input.read(buf)
      if (r == -1) break
      total += r
      if (total > maxBytes) error("Archivo de configuración demasiado grande dentro del respaldo.")
      out.write(buf, 0, r)
    }
    return out.toString(Charsets.UTF_8.name())
  }

  private fun copyBoundedToFile(
    input: ZipInputStream,
    dest: File,
    maxEntryBytes: Long,
    remainingTotalBytes: Long,
  ): Long {
    val cap = minOf(maxEntryBytes, remainingTotalBytes.coerceAtLeast(0L))
    var written = 0L
    FileOutputStream(dest).use { fos ->
      val buf = ByteArray(16 * 1024)
      while (true) {
        val r = input.read(buf)
        if (r == -1) break
        written += r
        if (written > cap) error("El respaldo supera el límite de tamaño seguro permitido.")
        fos.write(buf, 0, r)
      }
    }
    return written
  }

  companion object {
    private const val DB_ZIP_ENTRY = "db/pedidos_proveedores.db"
    private const val FILES_ZIP_PREFIX = "files/catalogos/"
    private const val BUSINESS_PROFILE_ZIP_ENTRY = "config/business_profile.json"
    private const val PRICING_SETTINGS_ZIP_ENTRY = "config/pricing_settings.json"
    private const val MAX_SINGLE_ENTRY_BYTES = 120L * 1024L * 1024L
    private const val MAX_TOTAL_RESTORE_BYTES = 350L * 1024L * 1024L
    private const val MAX_CONFIG_ENTRY_BYTES = 256L * 1024L
    private const val MAX_RESTORE_ENTRIES = 5_000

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
