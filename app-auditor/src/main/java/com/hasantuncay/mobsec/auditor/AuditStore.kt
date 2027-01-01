package com.hasantuncay.mobsec.auditor

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.hasantuncay.mobsec.auditor.domain.answers
import com.hasantuncay.mobsec.core.auditor.data.StorageAuditorTrees
import com.hasantuncay.mobsec.core.auditor.models.AuditRecord
import com.hasantuncay.mobsec.core.auditor.models.AnnotationEntry
import kotlinx.serialization.encodeToString
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val answerDraftFileLock = Any()

internal class ArchiveFull : Exception()

@Serializable
data class AuditCreateDraft(val id: String = java.util.UUID.randomUUID().toString(), val target: String, val reviewer: String)
@Serializable
internal data class StoredAnswerDraft(
    val auditId: String,
    val treeId: String,
    val nodeId: String,
    val entry: AnnotationEntry,
    val choiceText: String? = null,
)

internal data class ArchiveReadResult(
    val records: List<AuditRecord>,
    val discardedSessionCount: Int,
    val incompatibleTopics: Map<String, Set<String>> = emptyMap(),
)

internal class AuditStore(context: Context) {
    internal var beforeArchiveRead: (() -> Unit)? = null
    internal var beforeArchiveWrite: (() -> Unit)? = null
    internal var beforeArchivePayloadWrite: (() -> Unit)? = null
    internal var beforeCreateDraftWrite: (() -> Unit)? = null
    internal var beforeAnswerDraftWrite: (() -> Unit)? = null
    private val file = AtomicFile(File(context.noBackupFilesDir, "reviews.v1"))
    private val alias = "auditor.reviews.v1"
    private val header = "MAS1".toByteArray()
    private val draftFile = AtomicFile(File(context.noBackupFilesDir, "review-create-draft.v1"))
    private val draftAlias = "auditor.create-draft.v1"
    private val draftHeader = "MAD1".toByteArray()
    private val answerDraftFile = AtomicFile(File(context.noBackupFilesDir, "review-answer-drafts.v1"))
    private val answerDraftAlias = "auditor.answer-drafts.v1"
    private val answerDraftHeader = "MAV1".toByteArray()

    private fun key(create: Boolean, keyAlias: String = alias): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        check(create)
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    fun read(): List<AuditRecord> {
        val bytes = readEncryptedArchive() ?: return emptyList()
        return decodeRecords(bytes).onEach { audit ->
            audit.sessions.forEach { (id, session) ->
                session.answers(requireNotNull(StorageAuditorTrees.getTree(id)))
            }
        }
    }

    fun readRecovering(): ArchiveReadResult {
        val bytes = readEncryptedArchive() ?: return ArchiveReadResult(emptyList(), 0)
        var discarded = 0
        val incompatible = mutableMapOf<String, Set<String>>()
        val recovered = decodeRecords(bytes).map { audit ->
            val sessions = audit.sessions.filter { (id, session) ->
                val tree = StorageAuditorTrees.getTree(id)
                val valid = tree != null && runCatching { session.answers(tree) }.isSuccess
                if (!valid) discarded++
                valid
            }
            val rejected = audit.sessions.keys - sessions.keys
            if (rejected.isNotEmpty()) incompatible[audit.id] = rejected
            if (sessions == audit.sessions) audit else audit.copy(sessions = sessions)
        }
        return ArchiveReadResult(recovered, discarded, incompatible)
    }

    private fun readEncryptedArchive(notifyRead: Boolean = true): ByteArray? {
        if (notifyRead) beforeArchiveRead?.invoke()
        if (!file.baseFile.exists()) return null
        val bytes = file.readFully()
        require(bytes.size >= 32 && bytes.copyOfRange(0, 4).contentEquals(header))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, bytes, 4, 12))
        cipher.updateAAD(header)
        return cipher.doFinal(bytes, 16, bytes.size - 16)
    }

    private fun decodeRecords(bytes: ByteArray): List<AuditRecord> {
        return Json.decodeFromString<List<AuditRecord>>(bytes.decodeToString())
    }

    fun write(records: List<AuditRecord>) {
        beforeArchiveWrite?.invoke()
        val existing = readEncryptedArchive(notifyRead = false)?.let(::decodeRecords).orEmpty().associateBy { it.id }
        val preserved = records.map { audit ->
            val invalid = existing[audit.id]?.sessions.orEmpty().filter { (id, session) ->
                val tree = StorageAuditorTrees.getTree(id)
                tree == null || runCatching { session.answers(tree) }.isFailure
            }
            invalid.forEach { (id, oldSession) ->
                require(audit.sessions[id] == null || audit.sessions[id] == oldSession) {
                    "Cannot overwrite an incompatible saved topic"
                }
            }
            if (invalid.isEmpty()) audit else audit.copy(sessions = invalid + audit.sessions)
        }
        val bytes = Json.encodeToString(preserved).toByteArray()
        if (bytes.size > 8 * 1024 * 1024) throw ArchiveFull()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(!file.baseFile.exists()))
        check(cipher.iv.size == 12)
        cipher.updateAAD(header)
        val ciphertext = cipher.doFinal(bytes)
        val output = file.startWrite()
        try {
            beforeArchivePayloadWrite?.invoke()
            output.write(header)
            output.write(cipher.iv)
            output.write(ciphertext)
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
    }

    fun readCreateDrafts(): List<AuditCreateDraft> {
        if (!draftFile.baseFile.exists()) return emptyList()
        val bytes = draftFile.readFully()
        require(bytes.size >= 32 && bytes.copyOfRange(0, 4).contentEquals(draftHeader))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(false, draftAlias), GCMParameterSpec(128, bytes, 4, 12))
        cipher.updateAAD(draftHeader)
        val json = cipher.doFinal(bytes, 16, bytes.size - 16).decodeToString()
        val drafts = runCatching { Json.decodeFromString<List<AuditCreateDraft>>(json) }.getOrElse {
            listOf(Json.decodeFromString<AuditCreateDraft>(json))
        }
        return drafts.filterNot { it.target.isBlank() && it.reviewer.isBlank() }
    }

    fun writeCreateDrafts(drafts: List<AuditCreateDraft>) {
        beforeCreateDraftWrite?.invoke()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(true, draftAlias))
        cipher.updateAAD(draftHeader)
        val encrypted = cipher.doFinal(Json.encodeToString(drafts).toByteArray())
        val output = draftFile.startWrite()
        try {
            output.write(draftHeader)
            output.write(cipher.iv)
            output.write(encrypted)
            draftFile.finishWrite(output)
        } catch (error: Exception) {
            draftFile.failWrite(output)
            throw error
        }
    }

    fun clearCreateDrafts() = writeCreateDrafts(emptyList())

    fun readAnswerDrafts(): List<StoredAnswerDraft> = synchronized(answerDraftFileLock) {
        if (!answerDraftFile.baseFile.exists()) emptyList()
        else {
            val bytes = answerDraftFile.readFully()
            require(bytes.size >= 32 && bytes.copyOfRange(0, 4).contentEquals(answerDraftHeader))
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(false, answerDraftAlias), GCMParameterSpec(128, bytes, 4, 12))
            cipher.updateAAD(answerDraftHeader)
            Json.decodeFromString(cipher.doFinal(bytes, 16, bytes.size - 16).decodeToString())
        }
    }

    fun writeAnswerDrafts(drafts: List<StoredAnswerDraft>) = synchronized(answerDraftFileLock) {
        beforeAnswerDraftWrite?.invoke()
        val records = readEncryptedArchive(notifyRead = false)?.let(::decodeRecords).orEmpty().associateBy { it.id }
        val protectedDrafts = readAnswerDrafts().filter { draft ->
            val record = records[draft.auditId] ?: return@filter false
            val tree = StorageAuditorTrees.getTree(draft.treeId)
            val session = record.sessions[draft.treeId]
            tree == null || draft.nodeId !in tree.nodes ||
                (session != null && runCatching { session.answers(tree) }.isFailure)
        }
        val nextByKey = drafts.associateBy { Triple(it.auditId, it.treeId, it.nodeId) }
        protectedDrafts.forEach { draft ->
            val replacement = nextByKey[Triple(draft.auditId, draft.treeId, draft.nodeId)]
            require(replacement == null || replacement == draft) { "Cannot overwrite an incompatible saved draft" }
        }
        val protectedByKey = protectedDrafts.associateBy { Triple(it.auditId, it.treeId, it.nodeId) }
        val preserved = (protectedByKey + nextByKey).values.toList()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(true, answerDraftAlias))
        cipher.updateAAD(answerDraftHeader)
        val plain = Json.encodeToString(preserved).toByteArray()
        if (plain.size > 8 * 1024 * 1024) throw ArchiveFull()
        val encrypted = cipher.doFinal(plain)
        val output = answerDraftFile.startWrite()
        try {
            output.write(answerDraftHeader)
            output.write(cipher.iv)
            output.write(encrypted)
            answerDraftFile.finishWrite(output)
        } catch (error: Exception) {
            answerDraftFile.failWrite(output)
            throw error
        }
    }
}
