package com.hasantuncay.mobsec.maswe0006.vulnerable

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.hasantuncay.mobsec.common.models.data.MasterclassData
import com.hasantuncay.mobsec.maswe0006.common.Maswe0006Vector
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ⚠️ VULNERABLE IMPLEMENTATION: MASWE-0006 (Sensitive Data Not Excluded From Backup)
 *
 * TECHNICAL OVERVIEW:
 * Violates OWASP MASVS-STORAGE-2 and MASTG-TEST-0006.
 * Root causes: CWE-200 (Information Exposure) and CWE-312 (Cleartext Storage).
 *
 * VULNERABILITY VECTORS:
 * 1. AUTOMATIC SYSTEM BACKUP: Default cloud backup without backup_rules exclusions uploads credentials to Google Drive.
 * 2. LOCAL BACKUP: `android:allowBackup="true"` allows adb backup extraction without root on physical device.
 * 3. DEVICE-TO-DEVICE TRANSFER: Absence of data_extraction_rules exclusions permits credential migration across devices.
 * 4. UNENCRYPTED BACKUP DATA: Plaintext SQLite and SharedPreferences files stored in backed-up locations.
 */
@Singleton
class Maswe0006VulnerableRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {

    suspend fun executeVector(
        vector: Maswe0006Vector,
        appData: MasterclassData
    ): String? = withContext(Dispatchers.IO) {
        when (vector) {
            Maswe0006Vector.AUTOMATIC_SYSTEM_BACKUP -> {
                val prefs = context.getSharedPreferences("maswe0006_cloud_backup_session", Context.MODE_PRIVATE)
                prefs.edit()
                    .putString("auth_token", "SYNTHETIC_TOKEN_MASWE0006")
                    .putString("user_email", "maswe0006.synthetic@example.test")
                    .apply()
                val prefsFile = File(context.filesDir.parentFile, "shared_prefs/maswe0006_cloud_backup_session.xml")
                Log.e("MASWE_0006", "Vector 1: Synthetic sensitive markers persisted in unexcluded SharedPreferences -> ${prefsFile.name}")
                "UNEXCLUDED PREFS FILE CREATED: ${prefsFile.name} (default backup eligibility observed; cloud upload was not performed)"
            }

            Maswe0006Vector.LOCAL_BACKUP -> {
                val dbFile = File(context.filesDir, "maswe0006_local_backup_vault.db")
                SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
                    db.execSQL("CREATE TABLE IF NOT EXISTS backup_marker (id INTEGER PRIMARY KEY, marker TEXT NOT NULL)")
                    db.insertOrThrow("backup_marker", null, ContentValues().apply {
                        put("marker", "SYNTHETIC_LOCAL_BACKUP_DATA_MASWE0006")
                    })
                }
                Log.e("MASWE_0006", "Vector 2: Synthetic SQLite file created in app filesDir -> ${dbFile.name}")
                "UNENCRYPTED SQLITE FILE CREATED: ${dbFile.name} (local backup/restore was not performed)"
            }

            Maswe0006Vector.DEVICE_TO_DEVICE_TRANSFER -> {
                val transferFile = File(context.filesDir, "maswe0006_migration_credentials.json")
                FileOutputStream(transferFile).use { fos ->
                    val payload = """{"refreshToken":"SYNTHETIC_REFRESH_TOKEN_MASWE0006","masterKey":"SYNTHETIC_KEY_MARKER_MASWE0006"}"""
                    fos.write(payload.toByteArray())
                }
                Log.e("MASWE_0006", "Vector 3: Synthetic markers stored without D2D transfer exclusions -> ${transferFile.name}")
                "TRANSFER-ELIGIBLE FILE CREATED: ${transferFile.name} (device transfer and restore were not performed)"
            }

            Maswe0006Vector.UNENCRYPTED_BACKUP_DATA -> {
                val cleartextFile = File(context.filesDir, "maswe0006_unencrypted_customer_records.sqlite")
                SQLiteDatabase.openOrCreateDatabase(cleartextFile, null).use { db ->
                    db.execSQL("CREATE TABLE IF NOT EXISTS customer_marker (id INTEGER PRIMARY KEY, name TEXT, credential TEXT)")
                    db.insertOrThrow("customer_marker", null, ContentValues().apply {
                        put("name", "SYNTHETIC_USER_MASWE0006")
                        put("credential", "SYNTHETIC_PASSWORD_MASWE0006")
                    })
                }
                Log.e("MASWE_0006", "Vector 4: Synthetic plaintext SQLite records stored in app filesDir -> ${cleartextFile.name}")
                "PLAINTEXT SQLITE DB CREATED: ${cleartextFile.name} (archive/restore behavior was not exercised)"
            }
        }
    }
}
