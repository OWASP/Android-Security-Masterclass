package com.hasantuncay.mobsec.auditor

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.hasantuncay.mobsec.auditor.domain.answers
import com.hasantuncay.mobsec.core.auditor.data.StorageAuditorTrees
import com.hasantuncay.mobsec.core.auditor.models.AuditRecord
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class ArchiveFull : Exception()

internal class AuditStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "reviews.v1"))
    private val alias = "auditor.reviews.v1"
    private val header = "MAS1".toByteArray()

    private fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        check(create)
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    fun read(): List<AuditRecord> {
        if (!file.baseFile.exists()) return emptyList()
        val bytes = file.readFully()
        require(bytes.size >= 32 && bytes.copyOfRange(0, 4).contentEquals(header))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, bytes, 4, 12))
        cipher.updateAAD(header)
        val json = cipher.doFinal(bytes, 16, bytes.size - 16).decodeToString()
        return Json.decodeFromString<List<AuditRecord>>(json).onEach { audit ->
            audit.sessions.forEach { (id, session) ->
                session.answers(requireNotNull(StorageAuditorTrees.getTree(id)))
            }
        }
    }

    fun write(records: List<AuditRecord>) {
        val bytes = Json.encodeToString(records).toByteArray()
        if (bytes.size > 8 * 1024 * 1024) throw ArchiveFull()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(!file.baseFile.exists()))
        check(cipher.iv.size == 12)
        cipher.updateAAD(header)
        val ciphertext = cipher.doFinal(bytes)
        val output = file.startWrite()
        try {
            output.write(header)
            output.write(cipher.iv)
            output.write(ciphertext)
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
    }
}
