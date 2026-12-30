package com.hasantuncay.mobsec.auditor

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hasantuncay.mobsec.auditor.domain.AuditReport
import com.hasantuncay.mobsec.core.auditor.models.*
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID

class ArchiveViewModel(application: Application) : AndroidViewModel(application) {
    private val store = AuditStore(application)
    private val resolver = application.contentResolver
    var records by mutableStateOf<List<AuditRecord>?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<Int?>(null)
    var draft by mutableStateOf(AnnotationEntry(""))
    private var output: (() -> ByteArray)? = null

    init { reload() }

    private fun <T> runIO(error: Int, work: () -> T, done: (T) -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { work() }
                busy = false
                done(result)
            } catch (e: CancellationException) {
                throw e
            } catch (_: ArchiveFull) {
                message = R.string.evidence_error
            } catch (_: Exception) {
                message = error
            } finally {
                busy = false
            }
        }
    }

    fun reload() = runIO(R.string.storage_error, store::read) { records = it }

    private fun persist(next: List<AuditRecord>, done: () -> Unit) {
        runIO(R.string.save_error, { store.write(next) }) {
            records = next
            done()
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
