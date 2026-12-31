package com.hasantuncay.mobsec.auditor

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hasantuncay.mobsec.auditor.domain.AuditReport
import com.hasantuncay.mobsec.auditor.contract.AuditArchiveState
import com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent
import com.hasantuncay.mobsec.auditor.contract.AuditArchiveEffect
import com.hasantuncay.mobsec.core.auditor.models.*
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

class ArchiveViewModel(application: Application) : AndroidViewModel(application) {
    private val navigation = application.getSharedPreferences("audit_navigation", Application.MODE_PRIVATE)
    private val _state = MutableStateFlow(AuditArchiveState(
        activeAuditId = navigation.getString("audit_id", null),
        activeTreeId = navigation.getString("tree_id", null),
    ))
    val uiState = _state.asStateFlow()
    private val effectChannel = Channel<AuditArchiveEffect>(Channel.BUFFERED)
    val effect = effectChannel.receiveAsFlow()
    private val store = AuditStore(application)
    private val resolver = application.contentResolver
    var records by mutableStateOf<List<AuditRecord>?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<Int?>(null)
    var draft: AnnotationEntry
        get() = _state.value.draft
        set(value) { processIntent(AuditArchiveIntent.DraftChanged(value)) }
    private var output: (() -> ByteArray)? = null
    private data class DraftKey(val auditId: String, val treeId: String, val nodeId: String)
    private var pendingDrafts = mutableMapOf<DraftKey, AnnotationEntry>()
    private var draftWriteQueued = false
    fun processIntent(intent: AuditArchiveIntent) {
        when (intent) {
            AuditArchiveIntent.Reload -> reload()
            is AuditArchiveIntent.DraftChanged -> _state.value = _state.value.copy(draft = intent.entry)
            is AuditArchiveIntent.PersistDraft -> {
                val record = records?.firstOrNull { it.id == intent.auditId } ?: return
                persistDraft(record, intent.treeId, intent.nodeId, intent.entry)
            }
            is AuditArchiveIntent.SetActiveLocation -> {
                navigation.edit().putString("audit_id", intent.auditId).putString("tree_id", intent.treeId).apply()
                val activeAudit = records?.firstOrNull { it.id == intent.auditId }
                val activeSession = intent.treeId?.let { activeAudit?.sessions?.get(it) }
                val activeNode = activeSession?.path?.lastOrNull()
                val restoredDraft = if (activeNode == null) AnnotationEntry("") else activeSession.annotations[activeNode] ?: AnnotationEntry("")
                _state.value = _state.value.copy(
                    activeAuditId = intent.auditId,
                    activeTreeId = intent.treeId,
                    draft = restoredDraft,
                )
            }
            AuditArchiveIntent.ClearError -> { message = null; _state.value = _state.value.copy(error = null) }
        }
    }
    fun persistDraft(audit: AuditRecord, treeId: String, nodeId: String, entry: AnnotationEntry) {
        pendingDrafts[DraftKey(audit.id, treeId, nodeId)] = entry
        if (busy || draftWriteQueued) return
        draftWriteQueued = true
        viewModelScope.launch {
            delay(350)
            draftWriteQueued = false
            flushDrafts()
        }
    }

    private fun flushDrafts() {
        if (busy || pendingDrafts.isEmpty() || records == null) return
        val changes = pendingDrafts.toMap()
        pendingDrafts.clear()
        val next = requireNotNull(records).map { audit ->
            val sessions = audit.sessions.toMutableMap()
            changes.forEach { (key, entry) ->
                if (key.auditId == audit.id) {
                    val previous = sessions[key.treeId]
                    val annotations = previous?.annotations.orEmpty() + (key.nodeId to entry)
                    sessions[key.treeId] = StoredSession(previous?.path ?: listOf(key.nodeId), System.currentTimeMillis(), annotations)
                }
            }
            if (sessions == audit.sessions) audit else audit.copy(sessions = sessions)
        }
        persist(next) { if (pendingDrafts.isNotEmpty()) flushDrafts() }
    }

    init { reload() }

    private fun publish() { _state.value = _state.value.copy(records = records, busy = busy, error = message) }

    private fun <T> runIO(error: Int, work: () -> T, done: (T) -> Unit) {
        if (busy) return
        busy = true
        publish()
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { work() }
                busy = false
                done(result)
                publish()
            } catch (e: CancellationException) {
                throw e
            } catch (_: ArchiveFull) {
                message = R.string.evidence_error
                publish()
            } catch (_: Exception) {
                message = error
                publish()
            } finally {
                busy = false
                publish()
            }
        }
    }

    fun reload() = runIO(R.string.storage_error, store::read) { records = it }

    private fun persist(next: List<AuditRecord>, done: () -> Unit) {
        runIO(R.string.save_error, { store.write(next) }) {
            records = next
            done()
            publish()
        }
    }

    fun create(target: String, reviewer: String, open: (String) -> Unit) {
        val record = AuditRecord(UUID.randomUUID().toString(), target.trim(), reviewer.trim(), System.currentTimeMillis())
        persist(listOf(record) + requireNotNull(records)) { open(record.id) }
    }

    fun delete(id: String, done: () -> Unit) =
        persist(requireNotNull(records).filterNot { it.id == id }, done)

    fun save(audit: AuditRecord, id: String, session: StoredSession?, done: () -> Unit) {
        val sessions = if (session == null) audit.sessions - id else audit.sessions + (id to session)
        persist(requireNotNull(records).map {
            if (it.id == audit.id) audit.copy(sessions = sessions) else it
        }, done)
    }

    fun attach(uri: Uri) {
        runIO(R.string.evidence_error, {
            val bytes = requireNotNull(resolver.openInputStream(uri)).use { input ->
                val data = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    require(data.size() + n <= 1024 * 1024)
                    data.write(buffer, 0, n)
                }
                require(data.size() > 0)
                data.toByteArray()
            }
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            digest to Base64.getEncoder().encodeToString(bytes)
        }) { (hash, data) -> draft = draft.copy(sha256 = hash, attachment = data) }
    }

    fun prepareReport(audit: AuditRecord) {
        output = {
            AuditReport.render(audit) { getApplication<Application>().getString(labelId(it)) }.toByteArray()
        }
    }

    fun prepareAttachment(entry: AnnotationEntry) {
        output = { Base64.getDecoder().decode(entry.attachment) }
    }

    fun export(uri: Uri?, report: Boolean) {
        val content = output
        output = null
        if (uri == null) return
        val error = if (report) R.string.export_failure else R.string.file_error
        runIO(error, {
            val bytes = requireNotNull(content).invoke()
            requireNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
        }) { message = if (report) R.string.export_ok else R.string.file_ok }
    }
}
