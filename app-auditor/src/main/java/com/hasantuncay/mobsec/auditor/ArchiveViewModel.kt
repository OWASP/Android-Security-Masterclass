package com.hasantuncay.mobsec.auditor

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hasantuncay.mobsec.auditor.domain.AuditReport
import com.hasantuncay.mobsec.auditor.contract.AuditArchiveState
import com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent
import com.hasantuncay.mobsec.auditor.contract.AuditAnswerDraftState
import com.hasantuncay.mobsec.core.auditor.data.StorageAuditorTrees
import com.hasantuncay.mobsec.core.auditor.models.*
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

class ArchiveViewModel @JvmOverloads internal constructor(
    application: Application,
    storeOverride: AuditStore? = null,
    attachmentStreamOverride: ((Uri) -> java.io.InputStream?)? = null,
    outputStreamOverride: ((Uri, String) -> java.io.OutputStream?)? = null,
) : AndroidViewModel(application) {
    private val navigation = application.getSharedPreferences("audit_navigation", Application.MODE_PRIVATE)
    private val _state = MutableStateFlow(AuditArchiveState(
        activeAuditId = navigation.getString("audit_id", null),
        activeTreeId = navigation.getString("tree_id", null),
        activeCategoryId = navigation.getString("category_id", null),
        searchOpen = navigation.getBoolean("search_open", false),
        createFormRequested = navigation.getBoolean("create_form_open", false),
        createFormOpen = navigation.getBoolean("create_form_open", false),
        createDraftId = navigation.getString("create_draft_id", null),
        dashboardQuery = navigation.getString("dashboard_query", "") ?: "",
        dashboardTopicFilter = navigation.getString("dashboard_filter", "all") ?: "all",
        categoryTopicFilter = navigation.getString("category_filter", "all") ?: "all",
    ))
    val uiState = _state.asStateFlow()
    internal val store = storeOverride ?: AuditStore(application)
    private val resolver = application.contentResolver
    private val openAttachmentStream = attachmentStreamOverride ?: resolver::openInputStream
    private val openOutputStream = outputStreamOverride ?: { uri, mode -> resolver.openOutputStream(uri, mode) }
    val records: List<AuditRecord>? get() = _state.value.records
    val busy: Boolean get() = _state.value.busy
    var message: Int?
        get() = _state.value.error
        set(value) { processIntent(AuditArchiveIntent.ShowError(value)) }
    var draft: AnnotationEntry
        get() = _state.value.draft
        set(value) { processIntent(AuditArchiveIntent.DraftChanged(value)) }
    private var output: (() -> ByteArray)? = null
    private data class PendingExport(val uri: Uri, val report: Boolean, val content: () -> ByteArray)
    private var pendingExport: PendingExport? = null
    private var createAttemptId: String? = null
    private data class DraftKey(val auditId: String, val treeId: String, val nodeId: String)
    private data class DraftValue(val entry: AnnotationEntry, val choiceText: String?)
    private data class LoadedArchive(
        val read: ArchiveReadResult,
        val createDrafts: List<AuditCreateDraft>,
        val answerDrafts: Result<List<StoredAnswerDraft>>,
        val migrationWarning: Boolean,
    )
    private var pendingDrafts = mutableMapOf<DraftKey, DraftValue>()
    private val incompatibleDrafts = mutableMapOf<DraftKey, DraftValue>()
    private var pendingLocation: AuditArchiveIntent.SetActiveLocation? = null
    private var draftWriteQueued = false
    private var draftWriteInFlight = false
    private var draftRevision = 0L
    private var draftStoreDirty = false
    private var draftFlushJob: Job? = null
    private var draftWriteNeedsRetry = false
    private var afterDraftWriteSuccess: (() -> Unit)? = null
    private var afterCreateDraftWriteSuccess: (() -> Unit)? = null
    private var holdBusyAfterIO = false
    private sealed interface CreateDraftWrite {
        val revision: Long
        data class Save(val drafts: List<AuditCreateDraft>, override val revision: Long) : CreateDraftWrite
    }
    private val createDraftWrites = Channel<CreateDraftWrite>(Channel.CONFLATED)
    private var createDraftRevision = 0L
    fun processIntent(intent: AuditArchiveIntent) {
        when (intent) {
            AuditArchiveIntent.Reload -> reload()
            is AuditArchiveIntent.DraftChanged -> _state.value = _state.value.copy(draft = intent.entry)
            is AuditArchiveIntent.DraftChoiceChanged -> _state.value = _state.value.copy(draftChoiceText = intent.choiceText)
            is AuditArchiveIntent.PersistDraft -> {
                val record = records?.firstOrNull { it.id == intent.auditId } ?: return
                persistDraft(record, intent.treeId, intent.nodeId, intent.entry)
            }
            is AuditArchiveIntent.SetActiveLocation -> {
                if (draftStoreDirty || draftWriteQueued || draftWriteInFlight || draftWriteNeedsRetry) {
                    pendingLocation = intent
                    scheduleDraftFlush(immediate = true)
                } else applyLocation(intent)
            }
            is AuditArchiveIntent.SetActiveCategory -> {
                val categoryChanged = _state.value.activeCategoryId != intent.categoryId
                navigation.edit().putString("category_id", intent.categoryId)
                    .apply { if (categoryChanged) remove("category_query").putString("category_filter", "all") }.apply()
                _state.value = _state.value.copy(
                    activeCategoryId = intent.categoryId,
                    categoryTopicFilter = if (categoryChanged) "all" else _state.value.categoryTopicFilter,
                )
            }
            is AuditArchiveIntent.SetSearchOpen -> {
                navigation.edit().putBoolean("search_open", intent.open).apply()
                _state.value = _state.value.copy(searchOpen = intent.open)
            }
            is AuditArchiveIntent.SetDashboardQuery -> {
                navigation.edit().putString("dashboard_query", intent.query).apply()
                _state.value = _state.value.copy(dashboardQuery = intent.query)
            }
            is AuditArchiveIntent.SetDashboardTopicFilter -> {
                navigation.edit().putString("dashboard_filter", intent.filter).apply()
                _state.value = _state.value.copy(dashboardTopicFilter = intent.filter)
            }
            is AuditArchiveIntent.SetCategoryTopicFilter -> {
                navigation.edit().putString("category_filter", intent.filter).apply()
                _state.value = _state.value.copy(categoryTopicFilter = intent.filter)
            }
            is AuditArchiveIntent.SetDraftNode -> {
                val current = _state.value
                val key = current.activeAuditId?.let { id -> current.activeTreeId?.let { treeId -> DraftKey(id, treeId, intent.nodeId ?: "") } }
                val saved = key?.let(pendingDrafts::get)
                val audit = records?.firstOrNull { it.id == current.activeAuditId }
                val sessionValue = current.activeTreeId?.let { audit?.sessions?.get(it) }
                val tree = current.activeTreeId?.let(StorageAuditorTrees::getTree)
                val committedChoice = if (tree != null && sessionValue != null && intent.nodeId != null) {
                    sessionValue.path.zipWithNext().firstOrNull { it.first == intent.nodeId }?.let { (from, to) ->
                        (tree.nodes[from] as? QuestionNode)?.options?.firstOrNull { it.next == to }?.text
                    }
                } else null
                val isCommitted = if (tree != null && sessionValue != null && intent.nodeId != null) {
                    sessionValue.path.zipWithNext().any { it.first == intent.nodeId }
                } else false
                val committedEntry = intent.nodeId?.let { sessionValue?.annotations?.get(it) }
                val hasUncommittedEdit = saved != null && (saved.entry != committedEntry || saved.choiceText != committedChoice)
                val useDraft = saved != null && (!isCommitted || hasUncommittedEdit)
                val restored = if (useDraft) saved?.entry else committedEntry
                _state.value = current.copy(
                    draftNodeId = intent.nodeId,
                    draft = restored ?: AnnotationEntry(""),
                    draftChoiceText = if (useDraft) saved?.choiceText else committedChoice,
                )
                if (useDraft) processIntent(AuditArchiveIntent.ShowNotice(R.string.draft_restored))
            }
            is AuditArchiveIntent.ShowError -> _state.value = _state.value.copy(error = intent.resourceId, inlineError = false)
            is AuditArchiveIntent.ShowNotice -> _state.value = _state.value.copy(notice = intent.resourceId)
            is AuditArchiveIntent.CreateDraftChanged -> {
                val updated = _state.value.createDrafts.filterNot { it.id == intent.id } + AuditCreateDraft(intent.id, intent.target, intent.reviewer)
                _state.value = _state.value.copy(createTarget = intent.target, createReviewer = intent.reviewer,
                    createDraftId = intent.id, createDrafts = updated, createDraftWritePending = true, createDraftWriteFailed = false)
                queueCreateDraftWrite(updated)
            }
            is AuditArchiveIntent.OpenCreateDraft -> {
                val draft = _state.value.createDrafts.firstOrNull { it.id == intent.id }
                val id = draft?.id ?: intent.id ?: UUID.randomUUID().toString()
                navigation.edit().putString("create_draft_id", id).apply()
                _state.value = _state.value.copy(createDraftId = id,
                    createTarget = draft?.target.orEmpty(), createReviewer = draft?.reviewer.orEmpty(),
                    createDraftWriteFailed = false)
                if (draft != null) processIntent(AuditArchiveIntent.ShowNotice(R.string.draft_restored))
            }
            is AuditArchiveIntent.ClearCreateDraft -> {
                val updated = _state.value.createDrafts.filterNot { it.id == intent.id }
                if (_state.value.createDraftId == intent.id) navigation.edit().remove("create_draft_id").apply()
                _state.value = _state.value.copy(createTarget = "", createReviewer = "", createDraftId = null,
                    createDrafts = updated, createDraftWritePending = true, createDraftWriteFailed = false)
                queueCreateDraftWrite(updated)
            }
            AuditArchiveIntent.RequestCreateForm -> {
                navigation.edit().putBoolean("create_form_open", true).apply()
                _state.value = _state.value.copy(createFormRequested = true, createFormOpen = true)
            }
            AuditArchiveIntent.ConsumeCreateFormRequest -> {
                _state.value = _state.value.copy(createFormRequested = false)
            }
            is AuditArchiveIntent.SetCreateFormOpen -> {
                navigation.edit().putBoolean("create_form_open", intent.open).apply()
                _state.value = _state.value.copy(createFormOpen = intent.open, createFormRequested = false, createCloseRequested = false)
            }
            AuditArchiveIntent.RequestCloseCreateForm -> _state.value = _state.value.copy(createCloseRequested = true)
            AuditArchiveIntent.ConsumeCloseCreateFormRequest -> _state.value = _state.value.copy(createCloseRequested = false)
            is AuditArchiveIntent.SetEditDetailsOpen -> _state.value = _state.value.copy(
                editDetailsOpen = intent.open,
                editDetailsCloseRequested = false,
            )
            AuditArchiveIntent.RequestCloseEditDetails -> _state.value = _state.value.copy(editDetailsCloseRequested = true)
            AuditArchiveIntent.ConsumeCloseEditDetailsRequest -> _state.value = _state.value.copy(editDetailsCloseRequested = false)
            AuditArchiveIntent.ClearError -> _state.value = _state.value.copy(error = null, inlineError = false)
            AuditArchiveIntent.ClearRecoveryNotice -> _state.value = _state.value.copy(recoveryNotice = false)
            AuditArchiveIntent.RetryPendingDrafts -> {
                draftWriteNeedsRetry = false
                publish(answerDraftWritePending = true)
                scheduleDraftFlush(immediate = true)
            }
            AuditArchiveIntent.RetryCreateDraft -> {
                _state.value = _state.value.copy(createDraftWritePending = true, createDraftWriteFailed = false)
                queueCreateDraftWrite(_state.value.createDrafts)
            }
        }
    }
    fun persistDraft(audit: AuditRecord, treeId: String, nodeId: String, entry: AnnotationEntry, choiceText: String? = _state.value.draftChoiceText) {
        val key = DraftKey(audit.id, treeId, nodeId)
        if (entry.note.isBlank() && entry.severity.isBlank() && entry.attachment.isBlank() && choiceText == null) pendingDrafts.remove(key)
        else pendingDrafts[key] = DraftValue(entry, choiceText)
        publish(answerDrafts = answerDraftStates())
        draftRevision++
        draftStoreDirty = true
        draftWriteNeedsRetry = false
        publish(answerDraftWritePending = true)
        scheduleDraftFlush()
    }

    fun flushPendingDrafts() {
        scheduleDraftFlush(immediate = true)
    }

    fun flushCreateDraft() {
        _state.value = _state.value.copy(createDraftWritePending = true, createDraftWriteFailed = false)
        queueCreateDraftWrite(_state.value.createDrafts)
    }

    private fun queueCreateDraftWrite(drafts: List<AuditCreateDraft>) {
        createDraftRevision++
        _state.value = _state.value.copy(createDraftWritePending = true, createDraftWriteFailed = false)
        createDraftWrites.trySend(CreateDraftWrite.Save(drafts, createDraftRevision))
    }

    private fun scheduleDraftFlush(immediate: Boolean = false) {
        if (draftWriteNeedsRetry || !draftStoreDirty) return
        if (draftWriteQueued) {
            if (!immediate) return
            draftFlushJob?.cancel()
        }
        draftWriteQueued = true
        draftFlushJob = viewModelScope.launch {
            if (!immediate) delay(350)
            draftWriteQueued = false
            draftFlushJob = null
            flushDrafts()
        }
    }

    private fun applyLocation(intent: AuditArchiveIntent.SetActiveLocation) {
        val previousAuditId = _state.value.activeAuditId
        val clearCategory = intent.auditId == null || previousAuditId != intent.auditId
        navigation.edit().putString("audit_id", intent.auditId).putString("tree_id", intent.treeId)
            .apply {
                if (clearCategory) remove("category_id").putBoolean("search_open", false)
                if (previousAuditId != intent.auditId) {
                    putString("dashboard_query", "").putString("dashboard_filter", "all")
                        .putString("category_filter", "all")
                }
            }.apply()
        val activeAudit = records?.firstOrNull { it.id == intent.auditId }
        val activeSession = intent.treeId?.let { activeAudit?.sessions?.get(it) }
        val activeNode = activeSession?.path?.lastOrNull()
        val key = if (intent.auditId != null && intent.treeId != null && activeNode != null) DraftKey(intent.auditId, intent.treeId, activeNode) else null
        val storedDraft = key?.let(pendingDrafts::get)
        val restoredDraft = storedDraft?.entry ?: activeNode?.let { activeSession?.annotations?.get(it) } ?: AnnotationEntry("")
        _state.value = _state.value.copy(activeAuditId = intent.auditId, activeTreeId = intent.treeId,
            activeCategoryId = if (clearCategory) null else _state.value.activeCategoryId,
            searchOpen = if (clearCategory) false else _state.value.searchOpen,
            dashboardQuery = if (previousAuditId != intent.auditId) "" else _state.value.dashboardQuery,
            dashboardTopicFilter = if (previousAuditId != intent.auditId) "all" else _state.value.dashboardTopicFilter,
            categoryTopicFilter = if (previousAuditId != intent.auditId) "all" else _state.value.categoryTopicFilter,
            draftNodeId = activeNode, draft = restoredDraft, draftChoiceText = storedDraft?.choiceText)
        pendingLocation = null
    }

    fun discardPendingDrafts(auditId: String, treeId: String, nodeId: String? = null, done: (() -> Unit)? = null) {
        val removed = pendingDrafts.keys.removeAll { key ->
            key.auditId == auditId && key.treeId == treeId && (nodeId == null || key.nodeId == nodeId)
        }
        if (removed) {
            publish(answerDrafts = answerDraftStates())
            draftRevision++
            draftStoreDirty = true
            draftWriteNeedsRetry = false
            publish(answerDraftWritePending = true)
            scheduleDraftFlush(immediate = true)
        }
        if (pendingDrafts.isEmpty()) {
            draftWriteNeedsRetry = false
            publish(draftWriteFailed = false)
        }
        if (done != null) afterDraftsPersisted(done)
    }

    fun discardDraft(audit: AuditRecord, treeId: String, nodeId: String, done: () -> Unit) {
        discardPendingDrafts(audit.id, treeId, nodeId)
        publish(draft = AnnotationEntry(""), draftChoiceText = null)
        afterDraftsPersisted(done)
    }

    private fun afterDraftsPersisted(done: () -> Unit) {
        if (!draftStoreDirty && !draftWriteInFlight && !draftWriteNeedsRetry) done()
        else {
            afterDraftWriteSuccess = done
            scheduleDraftFlush(immediate = true)
        }
    }

    private fun flushDrafts() {
        if (draftWriteInFlight) return
        if (!draftStoreDirty) {
            // A queued flush can start after a previous write has already cleared
            // dirty state. Still consume navigation deferred behind that queue.
            pendingLocation?.let { location ->
                applyLocation(location)
                processIntent(AuditArchiveIntent.ShowNotice(R.string.answer_draft_saved))
            }
            return
        }
        draftWriteInFlight = true
        val revision = draftRevision
        val snapshot = (incompatibleDrafts + pendingDrafts).map { (key, value) ->
            StoredAnswerDraft(key.auditId, key.treeId, key.nodeId, value.entry, value.choiceText)
        }
        viewModelScope.launch {
            val saved = runCatching { withContext(Dispatchers.IO) { store.writeAnswerDrafts(snapshot) } }.isSuccess
            draftWriteInFlight = false
            if (saved) {
                if (revision == draftRevision) draftStoreDirty = false
                draftWriteNeedsRetry = false
                publish(draftWriteFailed = false, answerDraftWritePending = draftStoreDirty, answerDrafts = answerDraftStates())
                if (!draftStoreDirty) {
                    val leavingAfterSave = pendingLocation != null
                    pendingLocation?.let(::applyLocation)
                    if (leavingAfterSave) processIntent(AuditArchiveIntent.ShowNotice(R.string.answer_draft_saved))
                    afterDraftWriteSuccess?.also { afterDraftWriteSuccess = null }?.invoke()
                }
            } else {
                draftWriteNeedsRetry = true
                publish(draftWriteFailed = true, answerDraftWritePending = false)
            }
            if (draftStoreDirty && !draftWriteNeedsRetry) scheduleDraftFlush(immediate = pendingLocation != null)
        }
    }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            createDraftWrites.receiveAsFlow().collect { change ->
                val writeResult = runCatching {
                    when (change) {
                        is CreateDraftWrite.Save -> store.writeCreateDrafts(change.drafts)
                    }
                }
                val saved = writeResult.isSuccess
                withContext(Dispatchers.Main.immediate) {
                    val isCurrent = change.revision == createDraftRevision
                    publish(createDraftWriteFailed = isCurrent && !saved, createDraftWritePending = !isCurrent)
                    if (saved && isCurrent) afterCreateDraftWriteSuccess?.also { afterCreateDraftWriteSuccess = null }?.invoke()
                }
            }
        }
        reload()
    }

    private fun publish(
        records: List<AuditRecord>? = _state.value.records,
        busy: Boolean = _state.value.busy,
        progressMessage: Int? = _state.value.progressMessage,
        error: Int? = _state.value.error,
        inlineError: Boolean = _state.value.inlineError,
        recoveryNotice: Boolean = _state.value.recoveryNotice,
        incompatibleTopics: Map<String, Set<String>> = _state.value.incompatibleTopics,
        incompatibleDraftCounts: Map<String, Int> = _state.value.incompatibleDraftCounts,
        draftWriteFailed: Boolean = _state.value.draftWriteFailed,
        answerDraftWritePending: Boolean = _state.value.answerDraftWritePending,
        createDraftWriteFailed: Boolean = _state.value.createDraftWriteFailed,
        createDraftWritePending: Boolean = _state.value.createDraftWritePending,
        draft: AnnotationEntry = _state.value.draft,
        draftChoiceText: String? = _state.value.draftChoiceText,
        draftNodeId: String? = _state.value.draftNodeId,
        answerDrafts: List<AuditAnswerDraftState> = _state.value.answerDrafts,
        createTarget: String = _state.value.createTarget,
        createReviewer: String = _state.value.createReviewer,
        createDraftId: String? = _state.value.createDraftId,
        createFormRequested: Boolean = _state.value.createFormRequested,
        createFormOpen: Boolean = _state.value.createFormOpen,
        createDrafts: List<AuditCreateDraft> = _state.value.createDrafts,
    ) {
        _state.value = _state.value.copy(records = records, busy = busy, progressMessage = progressMessage,
            error = error, inlineError = inlineError, recoveryNotice = recoveryNotice, incompatibleTopics = incompatibleTopics,
            incompatibleDraftCounts = incompatibleDraftCounts,
            draftWriteFailed = draftWriteFailed, createDraftWriteFailed = createDraftWriteFailed,
            answerDraftWritePending = answerDraftWritePending,
            createDraftWritePending = createDraftWritePending,
            draft = draft, draftNodeId = draftNodeId, draftChoiceText = draftChoiceText,
            answerDrafts = answerDrafts, createTarget = createTarget, createReviewer = createReviewer,
            createDraftId = createDraftId, createFormRequested = createFormRequested,
            createFormOpen = createFormOpen, createDrafts = createDrafts)
    }

    private fun <T> runIO(
        error: Int,
        work: () -> T,
        done: (T) -> Unit,
        failed: () -> Unit = {},
        progressMessage: Int = R.string.saving_audit,
        inlineErrorOnFailure: Boolean = false,
    ) {
        if (busy) return
        publish(busy = true, progressMessage = progressMessage, error = null, inlineError = false)
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { work() }
                done(result)
            } catch (e: CancellationException) {
                throw e
            } catch (_: ArchiveFull) {
                publish(error = error, inlineError = inlineErrorOnFailure)
                failed()
            } catch (_: Exception) {
                publish(error = error, inlineError = inlineErrorOnFailure)
                failed()
            } finally {
                publish(busy = holdBusyAfterIO, progressMessage = if (holdBusyAfterIO) progressMessage else null)
                scheduleDraftFlush()
            }
        }
    }

    private fun loadArchive(): LoadedArchive {
        val read = store.readRecovering()
        val createDrafts = runCatching { store.readCreateDrafts() }.getOrDefault(emptyList())
        val existingDrafts = runCatching { store.readAnswerDrafts() }
        if (existingDrafts.isFailure) return LoadedArchive(read, createDrafts, existingDrafts, false)

        val merged = linkedMapOf<Triple<String, String, String>, StoredAnswerDraft>()
        existingDrafts.getOrNull().orEmpty().forEach { draft ->
            merged[Triple(draft.auditId, draft.treeId, draft.nodeId)] = draft
        }
        var migratedCount = 0
        val migratedRecords = read.records.map { audit ->
            val sessions = audit.sessions.mapValues { (treeId, session) ->
                val tree = StorageAuditorTrees.getTree(treeId)
                val lastNode = session.path.lastOrNull()
                if (tree == null || lastNode == null || tree.nodes[lastNode] !is QuestionNode) session
                else {
                    val legacyEntry = session.annotations[lastNode] ?: return@mapValues session
                    val key = Triple(audit.id, treeId, lastNode)
                    if (key !in merged) merged[key] = StoredAnswerDraft(audit.id, treeId, lastNode, legacyEntry)
                    migratedCount++
                    session.copy(annotations = session.annotations - lastNode)
                }
            }
            if (sessions == audit.sessions) audit else audit.copy(sessions = sessions)
        }
        if (migratedCount == 0) return LoadedArchive(read, createDrafts, existingDrafts, false)

        val migratedDrafts = merged.values.toList()
        return try {
            store.writeAnswerDrafts(migratedDrafts)
            store.write(migratedRecords)
            LoadedArchive(read.copy(records = migratedRecords), createDrafts, Result.success(migratedDrafts), false)
        } catch (_: Exception) {
            LoadedArchive(read, createDrafts, Result.success(migratedDrafts), true)
        }
    }

    fun reload() = runIO(R.string.storage_error, ::loadArchive, done = { loaded ->
        val archiveRead = loaded.read
        val createDrafts = loaded.createDrafts
        val storedDraftResult = loaded.answerDrafts
        pendingDrafts.clear()
        incompatibleDrafts.clear()
        val validAuditIds = archiveRead.records.map { it.id }.toSet()
        val storedDrafts = storedDraftResult.getOrNull().orEmpty()
        storedDrafts.forEach { item ->
            val record = archiveRead.records.firstOrNull { it.id == item.auditId }
            val tree = StorageAuditorTrees.getTree(item.treeId)
            val session = record?.sessions?.get(item.treeId)
            val committedChoice = if (tree != null && session != null) {
                session.path.zipWithNext().firstOrNull { it.first == item.nodeId }?.let { (from, to) ->
                    (tree.nodes[from] as? QuestionNode)?.options?.firstOrNull { it.next == to }?.text
                }
            } else null
            val committedEntry = session?.annotations?.get(item.nodeId)
            val isStaleCommittedDraft = committedChoice != null && committedChoice == item.choiceText && committedEntry == item.entry
            val key = DraftKey(item.auditId, item.treeId, item.nodeId)
            val invalidTopic = archiveRead.incompatibleTopics[item.auditId]?.contains(item.treeId) == true
            if (item.auditId in validAuditIds && (invalidTopic || tree == null || item.nodeId !in tree.nodes)) {
                incompatibleDrafts[key] = DraftValue(item.entry, item.choiceText)
            } else if (item.auditId in validAuditIds && !isStaleCommittedDraft) {
                pendingDrafts[key] = DraftValue(item.entry, item.choiceText)
            }
        }
        val droppedDrafts = storedDrafts.size != pendingDrafts.size + incompatibleDrafts.size
        val activeAudit = archiveRead.records.firstOrNull { record -> record.id == _state.value.activeAuditId }
        val storedTreeId = _state.value.activeTreeId
        if (activeAudit == null && _state.value.activeAuditId != null) {
            applyLocation(AuditArchiveIntent.SetActiveLocation(null, null))
        } else if (storedTreeId != null && StorageAuditorTrees.getTree(storedTreeId) == null) {
            applyLocation(AuditArchiveIntent.SetActiveLocation(activeAudit?.id, null))
        }
        val activeSession = _state.value.activeTreeId?.let { treeId -> activeAudit?.sessions?.get(treeId) }
        val activeCreateDraft = createDrafts.firstOrNull { it.id == _state.value.createDraftId }
        val activeNode = activeSession?.path?.lastOrNull()
        val activeDraft = if (activeAudit != null && _state.value.activeTreeId != null && activeNode != null) {
            pendingDrafts[DraftKey(activeAudit.id, _state.value.activeTreeId!!, activeNode)]?.entry
                ?: activeSession.annotations[activeNode]
        } else null
        publish(
            records = archiveRead.records,
            recoveryNotice = archiveRead.discardedSessionCount > 0 || incompatibleDrafts.isNotEmpty() || storedDraftResult.isFailure || droppedDrafts || loaded.migrationWarning,
            incompatibleTopics = archiveRead.incompatibleTopics,
            incompatibleDraftCounts = incompatibleDrafts.keys.groupingBy { it.auditId }.eachCount(),
            draft = activeDraft ?: AnnotationEntry(""),
            draftNodeId = activeNode,
            draftChoiceText = activeNode?.let { nodeId -> activeAudit?.id?.let { id -> _state.value.activeTreeId?.let { treeId -> pendingDrafts[DraftKey(id, treeId, nodeId)]?.choiceText } } },
            answerDrafts = answerDraftStates(),
            createTarget = activeCreateDraft?.target ?: _state.value.createTarget,
            createReviewer = activeCreateDraft?.reviewer ?: _state.value.createReviewer,
            createDrafts = createDrafts,
        )
        if (droppedDrafts) {
            draftRevision++
            draftStoreDirty = true
            publish(answerDraftWritePending = true)
            scheduleDraftFlush()
        }
    }, progressMessage = R.string.loading)

    private fun persist(
        next: List<AuditRecord>,
        done: () -> Unit,
        failed: () -> Unit = {},
        publishRecords: Boolean = true,
        progressMessage: Int = R.string.saving_audit,
    ) {
        runIO(R.string.save_error, { store.write(next) }, done = {
            if (publishRecords) publish(records = next)
            done()
        }, failed = failed, progressMessage = progressMessage)
    }

    private fun answerDraftStates() = pendingDrafts.map { (key, value) ->
        AuditAnswerDraftState(key.auditId, key.treeId, key.nodeId, value.entry, value.choiceText)
    }

    fun create(target: String, reviewer: String, open: (String) -> Unit) {
        val record = AuditRecord(createAttemptId ?: UUID.randomUUID().toString(), target.trim(), reviewer.trim(), System.currentTimeMillis())
        createAttemptId = record.id
        fun finishCreate() {
            val remainingDrafts = _state.value.createDrafts.filterNot { it.id == _state.value.createDraftId }
            navigation.edit().remove("create_draft_id").apply()
            _state.value = _state.value.copy(createDraftId = null, createTarget = "", createReviewer = "", createDrafts = remainingDrafts)
            afterCreateDraftWriteSuccess = {
                createAttemptId = null
                processIntent(AuditArchiveIntent.ShowNotice(R.string.audit_created))
                open(record.id)
            }
            queueCreateDraftWrite(remainingDrafts)
        }
        if (records.orEmpty().any { it.id == record.id }) finishCreate()
        else persist(
            listOf(record) + requireNotNull(records),
            ::finishCreate,
            progressMessage = R.string.operation_create_audit,
        )
    }

    fun updateDetails(audit: AuditRecord, target: String, reviewer: String, done: () -> Unit) {
        val revised = audit.copy(target = target.trim(), reviewer = reviewer.trim())
        persist(requireNotNull(records).map { record -> if (record.id == audit.id) revised else record }, done = {
            processIntent(AuditArchiveIntent.ShowNotice(R.string.audit_updated))
            done()
        }, progressMessage = R.string.operation_update_audit)
    }

    fun delete(id: String, done: () -> Unit) =
        persist(requireNotNull(records).filterNot { it.id == id }, {
            val removedPending = pendingDrafts.keys.removeAll { it.auditId == id }
            val removedIncompatible = incompatibleDrafts.keys.removeAll { it.auditId == id }
            val removed = removedPending || removedIncompatible
            if (removed) {
                draftRevision++
                draftStoreDirty = true
                draftWriteNeedsRetry = false
            }
            holdBusyAfterIO = true
            publish(busy = true, answerDraftWritePending = draftStoreDirty, answerDrafts = answerDraftStates(),
                incompatibleDraftCounts = incompatibleDrafts.keys.groupingBy { it.auditId }.eachCount())
            if (pendingDrafts.isEmpty()) publish(draftWriteFailed = false)
            afterDraftsPersisted {
                holdBusyAfterIO = false
                publish(records = requireNotNull(records).filterNot { it.id == id }, busy = false, progressMessage = null)
                processIntent(AuditArchiveIntent.ShowNotice(R.string.audit_deleted))
                done()
            }
        }, publishRecords = false, progressMessage = R.string.operation_delete_audit)

    fun save(audit: AuditRecord, id: String, session: StoredSession?, inlineError: Boolean = false, done: () -> Unit) {
        val sessions = if (session == null) audit.sessions - id else audit.sessions + (id to session)
        persist(requireNotNull(records).map {
            if (it.id == audit.id) audit.copy(sessions = sessions) else it
        }, done, failed = {
            if (inlineError) publish(inlineError = true)
        })
    }

    fun attach(uri: Uri, auditId: String, treeId: String, nodeId: String) {
        runIO(R.string.evidence_error, {
            val bytes = requireNotNull(openAttachmentStream(uri)).use { input ->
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
        }, done = { (hash, data) ->
            if (_state.value.activeAuditId == auditId && _state.value.activeTreeId == treeId && _state.value.draftNodeId == nodeId) {
                val updated = draft.copy(sha256 = hash, attachment = data)
                draft = updated
                records?.firstOrNull { it.id == auditId }?.let { persistDraft(it, treeId, nodeId, updated) }
                processIntent(AuditArchiveIntent.ShowNotice(R.string.evidence_attached))
            }
        }, progressMessage = R.string.operation_read_evidence, inlineErrorOnFailure = true)
    }

    fun prepareReport(audit: AuditRecord) {
        output = {
            AuditReport.render(audit) { getApplication<Application>().withAuditLocale().getString(labelId(it)) }.toByteArray()
        }
    }

    fun prepareAttachment(entry: AnnotationEntry) {
        output = { Base64.getDecoder().decode(entry.attachment) }
    }

    fun export(uri: Uri?, report: Boolean) {
        val content = output
        if (uri == null) {
            output = null
            pendingExport = null
            processIntent(AuditArchiveIntent.ShowNotice(if (report) R.string.export_cancelled else R.string.file_selection_cancelled))
            return
        }
        if (content == null) return
        val pending = PendingExport(uri, report, content)
        pendingExport = pending
        runExport(pending)
    }

    fun retryExport() {
        pendingExport?.let(::runExport)
    }

    fun discardPendingExport() {
        pendingExport = null
        output = null
    }

    private fun runExport(pending: PendingExport) {
        val report = pending.report
        val error = if (report) R.string.export_failure else R.string.file_error
        processIntent(AuditArchiveIntent.ShowNotice(null))
        runIO(error, {
            val bytes = pending.content.invoke()
            requireNotNull(openOutputStream(pending.uri, "wt")).use { it.write(bytes) }
        }, done = {
            if (pendingExport === pending) {
                pendingExport = null
                output = null
            }
            processIntent(AuditArchiveIntent.ShowNotice(if (report) R.string.export_ok else R.string.file_ok))
        },
            progressMessage = if (report) R.string.operation_export_report else R.string.operation_copy_evidence)
    }
}
