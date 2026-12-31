package com.hasantuncay.mobsec.maswe0006.secure

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import com.hasantuncay.mobsec.common.models.data.MasterclassData
import com.hasantuncay.mobsec.maswe0006.common.Maswe0006Mitigation
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ✅ SECURE IMPLEMENTATION: MASWE-0006 (Backup Security & Exclusion Controls)
 *
 * TECHNICAL OVERVIEW:
 * Demonstrates OWASP MASVS-STORAGE-2 controls and project checks aligned with MASTG-TEST-0216.
 *
 * DEFENSE-IN-DEPTH MITIGATIONS:
 * 1. BACKUP EXCLUSION RULES: `backup_rules.xml` (API < 31) declares granular `<exclude>` tags for credentials and databases.
 * 2. MANIFEST LEVEL DISABLING: `android:allowBackup="false"` is observed in the merged application info.
 * 3. TRANSFER EXCLUSION: `data_extraction_rules.xml` (API 31+) separates cloud backups from device-to-device migration rules.
 * 4. CRYPTOGRAPHIC PRE-ENCRYPTION: AES-256-GCM uses a key managed by Android Keystore; hardware backing is device-dependent.
 */
@Singleton
class Maswe0006SecureRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {

    suspend fun executeMitigation(
        mitigation: Maswe0006Mitigation,
        appData: MasterclassData
    ): String? = withContext(Dispatchers.IO) {
        when (mitigation) {
            Maswe0006Mitigation.AUTOMATIC_SYSTEM_BACKUP -> {
                val path = "maswe0006_encrypted_vault.bin"
                val excluded = hasBackupExclusion("backup_rules", null, path)
                Log.i("MASWE_0006", "Legacy backup XML exclusion for encrypted vault: $excluded")
                if (excluded) "RULE PRESENT: The API 30-and-lower backup XML excludes the encrypted vault. Runtime backup behavior was not exercised."
                else "RULE MISSING: The API 30-and-lower backup XML does not exclude the encrypted vault."
            }

            Maswe0006Mitigation.LOCAL_BACKUP -> {
                val disabled = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP == 0
                Log.i("MASWE_0006", "Merged ApplicationInfo allows backup: ${!disabled}")
                if (disabled) "MANIFEST OBSERVATION: `android:allowBackup=\"false\"` is active. OEM device-to-device behavior still requires device testing."
                else "MANIFEST OBSERVATION: Backup is enabled in the merged application info."
            }

            Maswe0006Mitigation.DEVICE_TO_DEVICE_TRANSFER -> {
                // ✅ MITIGATION 3: API 31+ data_extraction_rules.xml with Device-Transfer Restrictions
                val fileName = "maswe0006_encrypted_vault.bin"
                val rulePresent = hasBackupExclusion("data_extraction_rules", "device-transfer", fileName)
                Log.i("MASWE_0006", "Device-transfer exclusion declared for encrypted vault: $rulePresent")
                if (rulePresent) "RULE PRESENT: The API 31+ device-transfer XML excludes the encrypted vault. OEM transfer behavior still requires device testing."
                else "RULE MISSING: The API 31+ device-transfer XML does not exclude the encrypted vault."
            }

            Maswe0006Mitigation.UNENCRYPTED_BACKUP_DATA -> {
                // ✅ MITIGATION 4: AES-256-GCM Pre-Encryption Before Storage
                val secretKey = getOrCreateVaultKey()
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, secretKey)
                val iv = cipher.iv

                // Exercise encryption with a fixed lab marker; do not copy live session or identity fields.
                val plainData = "SYNTHETIC_CONFIDENTIAL_DB_MARKER_MASWE0006"
                val cipherBytes = cipher.doFinal(plainData.toByteArray())

                val secureFile = File(context.filesDir, "maswe0006_encrypted_vault.bin")
                FileOutputStream(secureFile).use { fos ->
                    fos.write(iv)
                    fos.write(cipherBytes)
                }

                Log.i("MASWE_0006", "Synthetic data encrypted with an Android Keystore-managed AES-GCM key before write")
                "ENCRYPTED WITH AES-GCM: ${secureFile.name} (Android Keystore-managed key; hardware backing is device-dependent)"
            }
        }
    }

    private fun hasBackupExclusion(resourceName: String, containerName: String?, path: String): Boolean {
        val resourceId = context.resources.getIdentifier(resourceName, "xml", context.packageName)
        if (resourceId == 0) return false
        return context.resources.getXml(resourceId).use { parser ->
            var inContainer = containerName == null
            var found = false
            while (parser.eventType != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && parser.name == containerName) inContainer = true
                if (parser.eventType == org.xmlpull.v1.XmlPullParser.END_TAG && parser.name == containerName) inContainer = false
                if (inContainer && parser.eventType == org.xmlpull.v1.XmlPullParser.START_TAG &&
                    parser.name == "exclude" && parser.getAttributeValue(null, "path") == path
                ) found = true
                parser.next()
            }
            found
        }
    }

    private fun getOrCreateVaultKey(): SecretKey {
        val alias = "maswe0006_secure_vault_key_v1"
        val keyStore = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
