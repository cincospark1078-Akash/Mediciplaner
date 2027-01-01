package com.mediciplanner.app.data.backup

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.mediciplanner.app.BuildConfig
import com.mediciplanner.app.R
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.notification.ReminderScheduler
import com.mediciplanner.app.notification.ReminderSchedulingConfig
import kotlinx.coroutines.flow.first
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * BackupManager handles creating an exportable .zip archive containing:
 * 1. The Room SQLite database (medici.db)
 * 2. Captured prescription and medicine photos (medicine_images/)
 *
 * It uses MediaStore for modern scoped storage on Android 10+ (Q+) to save
 * directly to the user's Downloads folder, and supports restoring from a selected .zip.
 */
object BackupManager {

    private const val TAG = "BackupManager"
    const val BACKUP_DB_ENTRY_NAME = "medici.db"
    const val IMAGES_DIR_NAME = "medicine_images"
    const val DATASTORE_DIR_NAME = "datastore"
    private val BACKUP_DATASTORE_FILES = setOf(
        "medici_planner_prefs.preferences_pb",
        "active_patient_prefs.preferences_pb"
    )
    private const val MAX_ZIP_ENTRIES = 500
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 100L * 1024L * 1024L
    private const val MAX_SINGLE_ENTRY_BYTES = 50L * 1024L * 1024L
    private const val COPY_BUFFER_SIZE = 8192
    internal const val SUPPORTED_DB_VERSION = 24
    private val SQLITE_MAGIC_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
    internal val REQUIRED_DB_TABLES = setOf(
        "prescriptions",
        "medicines",
        "dose_schedules",
        "reminders",
        "follow_ups",
        "patients"
    )

    /**
     * Creates a zip backup containing the database and images directory,
     * saving it to the user's Downloads folder.
     */
    fun backupData(context: Context): Result<Uri> {
        var tempZipFile: File? = null
        return try {
            // 1. Close the Room Database so SQLite flushes WAL/SHM to the main DB file
            MediciDatabase.closeDatabase()

            // 2. Identify database file
            var dbFile = context.getDatabasePath(MediciDatabase.DATABASE_NAME)
            if (!dbFile.exists()) {
                val fallbackDb = context.getDatabasePath("medici_planner_db")
                if (fallbackDb.exists()) {
                    dbFile = fallbackDb
                }
            }

            if (!dbFile.exists() || !dbFile.isFile) {
                return Result.failure(IllegalStateException("Database file not found for backup"))
            }

            // 3. Identify images and datastore folders
            val imagesDir = File(context.filesDir, IMAGES_DIR_NAME)
            val datastoreDir = File(context.filesDir, DATASTORE_DIR_NAME)

            // 4. Create a temporary zip file in cache
            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "medici_backup_$timeStamp.zip"
            val zipFile = File(context.cacheDir, "temp_backup_$timeStamp.zip")
            tempZipFile = zipFile

            FileOutputStream(zipFile).use { fos ->
                ZipOutputStream(fos).use { zos ->
                    // Add database file
                    val dbEntry = ZipEntry(BACKUP_DB_ENTRY_NAME)
                    zos.putNextEntry(dbEntry)
                    FileInputStream(dbFile).use { fis ->
                        fis.copyTo(zos)
                    }
                    zos.closeEntry()

                    // Add images if directory exists
                    if (imagesDir.exists() && imagesDir.isDirectory) {
                        val images = imagesDir.listFiles()
                        if (images != null) {
                            for (image in images) {
                                if (image.isFile) {
                                    val entryPath = "$IMAGES_DIR_NAME/${image.name}"
                                    val imgEntry = ZipEntry(entryPath)
                                    zos.putNextEntry(imgEntry)
                                    FileInputStream(image).use { fis ->
                                        fis.copyTo(zos)
                                    }
                                    zos.closeEntry()
                                }
                            }
                        }
                    }

                    // Add DataStore preferences files if present
                    if (datastoreDir.exists() && datastoreDir.isDirectory) {
                        val prefsFiles = datastoreDir.listFiles()
                        if (prefsFiles != null) {
                            for (prefsFile in prefsFiles) {
                                if (prefsFile.isFile && prefsFile.name in BACKUP_DATASTORE_FILES) {
                                    val entryPath = "$DATASTORE_DIR_NAME/${prefsFile.name}"
                                    zos.putNextEntry(ZipEntry(entryPath))
                                    FileInputStream(prefsFile).use { fis ->
                                        fis.copyTo(zos)
                                    }
                                    zos.closeEntry()
                                }
                            }
                        }
                    }
                }
            }

            // 5. Save zip file to Downloads folder using MediaStore on Android 10+
            val savedUri = saveZipToDownloads(context, zipFile, fileName)

            Result.success(savedUri)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.e(TAG, "Error creating backup zip", e)
            }
            Result.failure(e)
        } finally {
            tempZipFile?.delete()
        }
    }

    /**
     * Saves a temporary zip file to the public Downloads folder.
     */
    private fun saveZipToDownloads(context: Context, sourceFile: File, fileName: String): Uri {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                ?: throw IOException("Failed to create MediaStore entry in Downloads")

            try {
                resolver.openOutputStream(uri)?.use { outputStream ->
                    FileInputStream(sourceFile).use { inputStream ->
                        inputStream.copyTo(outputStream)
                    }
                } ?: throw IOException("Failed to open output stream for MediaStore Uri")

                contentValues.clear()
                contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
                return uri
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            // Android 9 and lower or testing fallback
            @Suppress("DEPRECATION")
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!downloadsDir.exists()) {
                downloadsDir.mkdirs()
            }
            val destination = File(downloadsDir, fileName)
            sourceFile.copyTo(destination, overwrite = true)
            return Uri.fromFile(destination)
        }
    }

    /**
     * Restores data from the specified zip Uri:
     * 1. Closes Room database
     * 2. Extracts zip to temporary directory
     * 3. Replaces medici.db
     * 4. Replaces medicine_images folder
     */
    fun restoreData(context: Context, zipUri: Uri): Result<Unit> {
        var tempExtractDir: File? = null
        var rollbackDir: File? = null
        return try {
            // 1. Close existing database
            MediciDatabase.closeDatabase()

            val stamp = System.currentTimeMillis()
            val extractDir = File(context.cacheDir, "temp_restore_$stamp")
            tempExtractDir = extractDir
            if (extractDir.exists()) {
                extractDir.deleteRecursively()
            }
            extractDir.mkdirs()

            // 2. Unzip files to temporary directory with entry & size bounds
            val inputStream = context.contentResolver.openInputStream(zipUri)
                ?: throw IOException("Could not open input stream for selected backup file")

            inputStream.use { stream ->
                unzip(stream, extractDir)
            }

            // 3. Locate the expected database file at archive root only
            val extractedDb = File(extractDir, BACKUP_DB_ENTRY_NAME).takeIf { it.isFile }
                ?: File(extractDir, "medici_planner_db").takeIf { it.isFile }
                ?: throw IllegalStateException("No database file (medici.db) found in the backup archive")

            // 3b. Validate SQLite magic header, integrity, schema version, and required tables before touching live data
            validateSqliteDatabase(extractedDb)

            val targetDb = context.getDatabasePath(MediciDatabase.DATABASE_NAME)
            val oldDb = context.getDatabasePath("medici_planner_db")
            val targetImagesDir = File(context.filesDir, IMAGES_DIR_NAME)
            val targetDatastoreDir = File(context.filesDir, DATASTORE_DIR_NAME)
            val extractedImagesDir = File(extractDir, IMAGES_DIR_NAME)
            val extractedDatastoreDir = File(extractDir, DATASTORE_DIR_NAME)

            // 3c. Copy-aside current live DB, images, and backed-up prefs so failures roll back cleanly
            val backupDir = File(context.cacheDir, "temp_restore_rollback_$stamp")
            rollbackDir = backupDir
            if (backupDir.exists()) {
                backupDir.deleteRecursively()
            }
            backupDir.mkdirs()
            createRollbackSnapshot(
                rollbackDir = backupDir,
                targetDb = targetDb,
                oldDb = oldDb,
                targetImagesDir = targetImagesDir,
                targetDatastoreDir = targetDatastoreDir
            )

            try {
                // 4. Replace target database file
                targetDb.parentFile?.mkdirs()

                // Clean up old sqlite auxiliary files
                File(targetDb.path + "-wal").delete()
                File(targetDb.path + "-shm").delete()
                File(targetDb.path + "-journal").delete()

                if (oldDb.exists()) {
                    oldDb.delete()
                    File(oldDb.path + "-wal").delete()
                    File(oldDb.path + "-shm").delete()
                }

                extractedDb.copyTo(targetDb, overwrite = true)

                // 5. Replace medicine images cleanly (remove stale files from previous state)
                if (targetImagesDir.exists()) {
                    targetImagesDir.deleteRecursively()
                }
                targetImagesDir.mkdirs()

                if (extractedImagesDir.exists() && extractedImagesDir.isDirectory) {
                    extractedImagesDir.listFiles()?.forEach { image ->
                        if (image.isFile) {
                            val destFile = File(targetImagesDir, image.name)
                            image.copyTo(destFile, overwrite = true)
                        }
                    }
                }

                // 6. Restore DataStore preferences if included in backup
                if (extractedDatastoreDir.exists() && extractedDatastoreDir.isDirectory) {
                    if (!targetDatastoreDir.exists()) {
                        targetDatastoreDir.mkdirs()
                    }
                    extractedDatastoreDir.listFiles()?.forEach { prefsFile ->
                        if (prefsFile.isFile && prefsFile.name in BACKUP_DATASTORE_FILES) {
                            val destFile = File(targetDatastoreDir, prefsFile.name)
                            prefsFile.copyTo(destFile, overwrite = true)
                        }
                    }
                }
            } catch (e: Exception) {
                restoreFromRollbackSnapshot(
                    rollbackDir = backupDir,
                    targetDb = targetDb,
                    oldDb = oldDb,
                    targetImagesDir = targetImagesDir,
                    targetDatastoreDir = targetDatastoreDir
                )
                throw e
            }

            // Reset one-time doseUnit repair flag so restored pre-sync backups get repaired on next launch
            MediciDatabase.resetBlankDoseUnitRepairFlag(context)

            Result.success(Unit)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.e(TAG, "Error restoring backup", e)
            }
            Result.failure(e)
        } finally {
            tempExtractDir?.deleteRecursively()
            rollbackDir?.deleteRecursively()
        }
    }

    private fun createRollbackSnapshot(
        rollbackDir: File,
        targetDb: File,
        oldDb: File,
        targetImagesDir: File,
        targetDatastoreDir: File
    ) {
        val dbBackupDir = File(rollbackDir, "db").apply { mkdirs() }
        listOf(
            targetDb,
            File(targetDb.path + "-wal"),
            File(targetDb.path + "-shm"),
            File(targetDb.path + "-journal"),
            oldDb,
            File(oldDb.path + "-wal"),
            File(oldDb.path + "-shm")
        ).forEach { file ->
            if (file.isFile) {
                file.copyTo(File(dbBackupDir, file.name), overwrite = true)
            }
        }
        if (targetImagesDir.exists() && targetImagesDir.isDirectory) {
            val imagesBackupDir = File(rollbackDir, IMAGES_DIR_NAME).apply { mkdirs() }
            targetImagesDir.listFiles()?.forEach { image ->
                if (image.isFile) {
                    image.copyTo(File(imagesBackupDir, image.name), overwrite = true)
                }
            }
        }
        if (targetDatastoreDir.exists() && targetDatastoreDir.isDirectory) {
            val datastoreBackupDir = File(rollbackDir, DATASTORE_DIR_NAME).apply { mkdirs() }
            targetDatastoreDir.listFiles()?.forEach { prefsFile ->
                if (prefsFile.isFile && prefsFile.name in BACKUP_DATASTORE_FILES) {
                    prefsFile.copyTo(File(datastoreBackupDir, prefsFile.name), overwrite = true)
                }
            }
        }
    }

    private fun restoreFromRollbackSnapshot(
        rollbackDir: File,
        targetDb: File,
        oldDb: File,
        targetImagesDir: File,
        targetDatastoreDir: File
    ) {
        runCatching {
            val dbBackupDir = File(rollbackDir, "db")
            targetDb.parentFile?.mkdirs()
            listOf(
                targetDb,
                File(targetDb.path + "-wal"),
                File(targetDb.path + "-shm"),
                File(targetDb.path + "-journal"),
                oldDb,
                File(oldDb.path + "-wal"),
                File(oldDb.path + "-shm")
            ).forEach { file ->
                val saved = File(dbBackupDir, file.name)
                if (saved.isFile) {
                    saved.copyTo(file, overwrite = true)
                } else if (file.exists()) {
                    file.delete()
                }
            }

            val imagesBackupDir = File(rollbackDir, IMAGES_DIR_NAME)
            if (targetImagesDir.exists()) {
                targetImagesDir.deleteRecursively()
            }
            if (imagesBackupDir.exists() && imagesBackupDir.isDirectory) {
                targetImagesDir.mkdirs()
                imagesBackupDir.listFiles()?.forEach { image ->
                    if (image.isFile) {
                        image.copyTo(File(targetImagesDir, image.name), overwrite = true)
                    }
                }
            }

            val datastoreBackupDir = File(rollbackDir, DATASTORE_DIR_NAME)
            if (datastoreBackupDir.exists() && datastoreBackupDir.isDirectory) {
                targetDatastoreDir.mkdirs()
                datastoreBackupDir.listFiles()?.forEach { prefsFile ->
                    if (prefsFile.isFile && prefsFile.name in BACKUP_DATASTORE_FILES) {
                        prefsFile.copyTo(File(targetDatastoreDir, prefsFile.name), overwrite = true)
                    }
                }
            }
        }
    }

    /**
     * Verifies the file starts with the SQLite 3 magic header and contains MediciPlanner's core tables.
     */
    internal fun validateSqliteDatabase(dbFile: File) {
        if (!dbFile.isFile || dbFile.length() < SQLITE_MAGIC_HEADER.size) {
            throw IllegalStateException("Backup database file is invalid or truncated")
        }
        val header = ByteArray(SQLITE_MAGIC_HEADER.size)
        FileInputStream(dbFile).use { fis ->
            val read = fis.read(header)
            if (read != SQLITE_MAGIC_HEADER.size || !header.contentEquals(SQLITE_MAGIC_HEADER)) {
                throw IllegalStateException("Backup database file has an invalid SQLite header")
            }
        }
        val foundTables = mutableSetOf<String>()
        val currentDbVersion = resolveSupportedDbVersion()
        SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { sqlite ->
            sqlite.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                if (!cursor.moveToFirst() || !cursor.getString(0).equals("ok", ignoreCase = true)) {
                    throw IllegalStateException("Backup database failed integrity check")
                }
            }
            sqlite.rawQuery("PRAGMA user_version", null).use { cursor ->
                if (cursor.moveToFirst()) {
                    val backupVersion = cursor.getInt(0)
                    if (backupVersion > currentDbVersion) {
                        throw IllegalStateException(
                            "Backup database version ($backupVersion) is newer than supported ($currentDbVersion)"
                        )
                    }
                }
            }
            sqlite.rawQuery(
                "SELECT name FROM sqlite_master WHERE type = 'table'",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    foundTables.add(cursor.getString(0))
                }
            }
        }
        val missingTables = REQUIRED_DB_TABLES - foundTables
        if (missingTables.isNotEmpty()) {
            throw IllegalStateException("Backup database is missing required tables: $missingTables")
        }
    }

    internal fun resolveSupportedDbVersion(): Int {
        val migrationMax = runCatching {
            MediciDatabase.Companion::class.java.declaredMethods
                .filter { it.name.startsWith("getMIGRATION_") }
                .mapNotNull { method ->
                    runCatching {
                        (method.invoke(MediciDatabase.Companion) as? androidx.room.migration.Migration)?.endVersion
                    }.getOrNull()
                }
                .maxOrNull() ?: 0
        }.getOrDefault(0)
        return maxOf(SUPPORTED_DB_VERSION, migrationMax)
    }

    /**
     * Extracts a zip input stream safely with Zip Slip, entry-count, and uncompressed-size checks.
     */
    fun unzip(zipStream: InputStream, targetDir: File) {
        val canonicalDestination = targetDir.canonicalPath
        val buffer = ByteArray(COPY_BUFFER_SIZE)
        var entryCount = 0
        var totalBytesWritten = 0L

        ZipInputStream(zipStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw SecurityException("Backup archive exceeds maximum entry limit ($MAX_ZIP_ENTRIES)")
                }

                val newFile = File(targetDir, entry.name)

                // Prevent Zip Slip vulnerability
                val canonicalNewFile = newFile.canonicalPath
                if (!canonicalNewFile.startsWith(canonicalDestination + File.separator) && canonicalNewFile != canonicalDestination) {
                    throw SecurityException("Zip entry is outside of target directory: ${entry.name}")
                }

                if (entry.isDirectory) {
                    newFile.mkdirs()
                } else {
                    newFile.parentFile?.mkdirs()
                    var entryBytesWritten = 0L
                    FileOutputStream(newFile).use { fos ->
                        var bytesRead = zis.read(buffer)
                        while (bytesRead != -1) {
                            entryBytesWritten += bytesRead
                            totalBytesWritten += bytesRead
                            if (entryBytesWritten > MAX_SINGLE_ENTRY_BYTES) {
                                throw SecurityException("Backup entry exceeds maximum allowed size")
                            }
                            if (totalBytesWritten > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                                throw SecurityException("Backup archive exceeds maximum uncompressed size")
                            }
                            fos.write(buffer, 0, bytesRead)
                            bytesRead = zis.read(buffer)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    /**
     * Re-schedules pending medicine, follow-up, and slot-group alarms from the restored database,
     * skipping any archived patients.
     */
    suspend fun rescheduleAlarmsAfterRestore(context: Context): Result<Unit> {
        return try {
            val db = MediciDatabase.getDatabase(context)
            val archivedPatientIds = db.patientDao().getArchivedPatientIds().toSet()
            val pendingReminders = db.reminderDao().getAllPendingReminders()
                .filter { it.patientId == null || it.patientId !in archivedPatientIds }
            val scheduler = ReminderScheduler(context)

            for (reminder in pendingReminders) {
                val medicineName = db.prescriptionDao().getMedicineNameByScheduleId(reminder.doseScheduleId)
                    ?: context.getString(R.string.today_medicines_header)
                scheduler.scheduleReminder(reminder, medicineName)
            }

            val activeFollowUps = db.followUpDao().getActiveReminderFollowUps()
                .filter { it.patientId == null || it.patientId !in archivedPatientIds }
            for (followUp in activeFollowUps) {
                scheduler.scheduleFollowUpReminder(followUp)
            }

            if (ReminderSchedulingConfig.USE_SLOT_GROUP_SCHEDULING) {
                val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
                val activePatients = db.patientDao().getAllPatients().first()
                val targetPatientIds = buildSet<Long?> {
                    activePatients.forEach { add(it.id) }
                    pendingReminders.forEach { add(it.patientId) }
                    if (isEmpty()) add(null)
                }
                for (pid in targetPatientIds) {
                    for (slot in DoseSlot.values()) {
                        if (slot == DoseSlot.CUSTOM) continue
                        scheduler.scheduleSlotGroupAlarmSuspend(context, patientId = pid, date = today, slot = slot)
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.e(TAG, "Error rescheduling alarms after restore", e)
            }
            Result.failure(e)
        }
    }

    /**
     * Restarts the application cleanly after data restoration.
     */
    fun restartApp(context: Context, killProcess: Boolean = true) {
        val packageManager = context.packageManager
        val intent = packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        if (intent != null) {
            context.startActivity(intent)
        }

        if (killProcess) {
            val isTest = try {
                Class.forName("org.robolectric.Robolectric") != null
            } catch (e: ClassNotFoundException) {
                false
            }
            if (!isTest) {
                Runtime.getRuntime().exit(0)
            }
        }
    }
}
