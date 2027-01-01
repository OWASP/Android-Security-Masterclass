package com.hasantuncay.mobsec.auditor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.selectableGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hasantuncay.mobsec.auditor.contract.AuditorUiState
import com.hasantuncay.mobsec.auditor.domain.answers
import com.hasantuncay.mobsec.auditor.domain.severities
import com.hasantuncay.mobsec.core.auditor.models.*

@Composable
internal fun SectionScreen(
    audit: AuditRecord,
    tree: AuditorTree,
    archive: ArchiveViewModel,
    back: () -> Unit,
    vm: AuditorViewModel = viewModel()
) {
    val stored = audit.sessions[tree.id]
    val path = stored?.path ?: listOf(tree.startNode)
    val notes = stored?.annotations.orEmpty()
    var editingIndex by rememberSaveable(audit.id, tree.id) { mutableStateOf<Int?>(null) }
    val nodeId = editingIndex?.takeIf { it in path.indices }?.let(path::get) ?: path.last()
    val state by vm.uiState.collectAsStateWithLifecycle()
    val archiveState by archive.uiState.collectAsStateWithLifecycle()
    var reset by remember { mutableStateOf(false) }
    var cancelEditConfirm by rememberSaveable(audit.id, tree.id) { mutableStateOf(false) }
    var branchChangeConfirm by remember { mutableStateOf(false) }
    var pendingChoice by remember { mutableStateOf<Pair<Option, AnnotationEntry>?>(null) }
    LaunchedEffect(audit.id, tree.id, editingIndex) {
        val editPath = editingIndex?.takeIf { it in path.indices }?.let { path.take(it + 1) } ?: path
        vm.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditorIntent.LoadTree(tree.id, editPath))
    }
    LaunchedEffect(audit.id, tree.id, nodeId) {
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetDraftNode(nodeId))
    }

    if (vm.currentMasweId != tree.id || vm.currentNodeId != nodeId) {
        LinearProgressIndicator()
        return
    }
    if (reset) Confirm(R.string.restart, R.string.reset_prompt, { reset = false }, destructive = true,
        explanationArgs = listOf(tree.id.uppercase()), subject = {
            Text(tree.id.uppercase(), style = MaterialTheme.typography.labelLarge)
            Text(str(labelId(tree.title)), style = MaterialTheme.typography.titleMedium)
        },
        confirmLabel = R.string.reset_confirm_action, contextLabel = str(R.string.audit_impact,
            path.size - 1, notes.values.count { it.attachment.isNotEmpty() },
            archiveState.answerDrafts.count { it.auditId == audit.id && it.treeId == tree.id })) {
        archive.save(audit, tree.id, null) {
            archive.discardPendingDrafts(audit.id, tree.id) {
                archive.draft = AnnotationEntry("")
                archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.DraftChoiceChanged(null))
                archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ShowNotice(R.string.audit_reset))
                vm.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditorIntent.ResetSession)
            }
        }
    }
    val editPrevious = {
        editingIndex = path.lastIndex - 1
        archive.draft = notes[path[path.lastIndex - 1]] ?: AnnotationEntry("")
    }
    val cancelPreviousEdit = {
        archive.discardPendingDrafts(audit.id, tree.id, nodeId)
        editingIndex = null
        archive.draft = notes[path.last()] ?: AnnotationEntry("")
    }
    val baselineEntry = notes[nodeId] ?: AnnotationEntry("")
    val baselineChoice = if (editingIndex != null) {
        path.zipWithNext().firstOrNull { it.first == nodeId }?.let { (from, to) ->
            (tree.nodes[from] as? QuestionNode)?.options?.firstOrNull { it.next == to }?.text
        }
    } else null
    if (cancelEditConfirm) {
        DiscardEditConfirmation(
            dismiss = { cancelEditConfirm = false },
            confirm = { cancelPreviousEdit() },
        )
    }
    val commitChoice: (Option, AnnotationEntry) -> Unit = { option, entry ->
        val editPath = editingIndex?.takeIf { it in path.indices }?.let { path.take(it + 1) } ?: path
        val branchChanged = editingIndex != null && path.getOrNull(editPath.lastIndex + 1) != option.next
        val sameBranch = editingIndex != null && !branchChanged
        val (nextPath, nextAnnotations) = when {
            sameBranch -> path to (notes + (nodeId to entry))
            branchChanged -> replayCompatibleAnswers(tree, path, editPath, option, entry, notes)
            else -> (editPath + option.next) to (notes.filterKeys { it in editPath } + (nodeId to entry))
        }
        archive.save(audit, tree.id, StoredSession(nextPath, System.currentTimeMillis(), nextAnnotations), inlineError = true) {
            archive.discardPendingDrafts(audit.id, tree.id, if (branchChanged) null else nodeId) {
                archive.draft = AnnotationEntry("")
                archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.DraftChoiceChanged(null))
                archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ShowNotice(
                    if (editingIndex != null) R.string.answer_updated else R.string.answer_saved,
                ))
                editingIndex = null
                vm.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditorIntent.LoadTree(tree.id, nextPath))
            }
        }
    }
    if (branchChangeConfirm) pendingChoice?.let { pending ->
        val editPath = editingIndex?.takeIf { it in path.indices }?.let { path.take(it + 1) } ?: path
        val (newPath, retained) = replayCompatibleAnswers(tree, path, editPath, pending.first, pending.second, notes)
        val removed = (path.size - newPath.size).coerceAtLeast(0)
        val lostAttachments = notes.count { (id, answer) ->
            answer.attachment.isNotEmpty() && retained[id]?.attachment != answer.attachment
        }
        Confirm(
            label = R.string.audit_change_scope,
            title = R.string.audit_remove_later,
            explanation = R.string.branch_change_prompt,
            destructive = true,
            dismiss = { branchChangeConfirm = false; pendingChoice = null },
            explanationArgs = listOf(tree.id.uppercase(), removed),
            contextLabel = str(R.string.audit_impact, removed, lostAttachments,
                archiveState.answerDrafts.count { it.auditId == audit.id && it.treeId == tree.id }),
        ) { commitChoice(pending.first, pending.second) }
    }
    val selectQuestionChoice: (Option, AnnotationEntry) -> Unit = { option, entry ->
        val editPath = editingIndex?.takeIf { it in path.indices }?.let { path.take(it + 1) } ?: path
        val branchChanged = editingIndex != null && path.getOrNull(editPath.lastIndex + 1) != option.next
        val losesAnswers = branchChanged &&
            replayCompatibleAnswers(tree, path, editPath, option, entry, notes).first.size < path.size
        if (losesAnswers) {
            pendingChoice = option to entry
            branchChangeConfirm = true
        } else commitChoice(option, entry)
    }
    val noteFocus = remember(nodeId) { FocusRequester() }
    key(nodeId) {
        Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val handler = LocalUriHandler.current
            TextButton(onClick = {
                runCatching { handler.openUri("https://mas.owasp.org/MASWE/MASVS-STORAGE/${tree.id.uppercase()}/") }
                    .onFailure { archive.message = R.string.link_error }
            }) { Text(if (state is AuditorUiState.Result) tree.id.uppercase() else str(R.string.step, tree.id.uppercase(), path.size)) }
            if (state is AuditorUiState.Question) {
                val steps = tree.nodes.keys.count { it.matches(Regex("q[0-9]+")) && tree.nodes[it] is QuestionNode }
                val step = (editingIndex ?: path.lastIndex) + 1
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(steps) { index ->
                        Surface(Modifier.weight(1f).height(4.dp), shape = MaterialTheme.shapes.small,
                            color = if (index < step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant) {}
                    }
                }
            }
            val result = state is AuditorUiState.Result
            Text(str(labelId(tree.title)),
                style = if (result) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodySmall,
                color = if (result) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            when (val current = state) {
                is AuditorUiState.Question -> Question(
                    current.node, archive, audit.id, tree.id, nodeId,
                    editing = editingIndex != null, baselineEntry = baselineEntry, baselineChoice = baselineChoice,
                    showSaveAction = false, noteFocus = noteFocus,
                ) { option, entry -> selectQuestionChoice(option, entry) }
                is AuditorUiState.Result -> {
                    OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatusBadge(current.node.status)
                    Text(str(labelId(current.node.detail)))
                    val missing = stored?.answers(tree)?.indexOfFirst { it.choice.text in setOf("unsure", "scope_unknown") } ?: -1
                    if (missing >= 0) {
                        OutlinedButton(enabled = !archive.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            onClick = { editingIndex = missing; archive.draft = notes[path[missing]] ?: AnnotationEntry("") }) {
                            Text(str(R.string.audit_resumewarning))
                        }
                    }
                    }
                    }
                    Text(str(R.string.audit_answer_list), style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() })
                    stored?.answers(tree)?.forEachIndexed { index, answer ->
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                val option = answer.choice
                                val entry = answer.evidence
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(if (index == 0) str(R.string.audit_scope) else "K$index",
                                        modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                                    Text(str(labelId(if (option.text == "unsure") "warning" else option.text)),
                                        modifier = Modifier.weight(1.6f, fill = false),
                                        color = if (option.text == "no") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelMedium)
                                }
                                Text(str(labelId(answer.question.text)), style = MaterialTheme.typography.titleSmall)
                                if (option.reviewNote.isNotEmpty()) {
                                    Text(str(labelId(entry.severity.ifBlank { "unrated" })), color = MaterialTheme.colorScheme.error)
                                    Text(str(labelId(option.reviewNote)))
                                }
                                if (option.text == "unsure" || option.reviewNote.isNotEmpty()) Text(str(labelId(answer.question.evidence)))
                                if (entry.note.isNotEmpty()) Text(entry.note)
                                if (entry.attachment.isNotEmpty()) Attachment(entry, archive)
                                TextButton(enabled = !archive.busy, onClick = {
                                    editingIndex = index
                                    archive.draft = entry
                                }) { Text(str(R.string.edit_answer)) }
                            }
                        }
                    }
                }
                AuditorUiState.Loading -> LinearProgressIndicator()
                else -> Text(str(R.string.invalid))
            }
            if (editingIndex == null && path.size > 1) {
                OutlinedButton(enabled = !archive.busy, onClick = editPrevious) { Text(str(R.string.previous)) }
                TextButton(enabled = !archive.busy, onClick = { reset = true }) { Text(str(R.string.restart)) }
            }
        }
        if (state is AuditorUiState.Result) {
            Button(enabled = !archive.busy, onClick = back, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(str(R.string.menu))
            }
        }
        (state as? AuditorUiState.Question)?.let { questionState ->
            val selected = questionState.node.options.firstOrNull { it.text == archiveState.draftChoiceText }
            val entry = archiveState.draft
            val ready = selected != null && when (selected.text) {
                "scope_no", "no" -> entry.note.isNotBlank() && (selected.text != "no" || entry.severity in severities)
                "yes" -> entry.note.isNotBlank() || entry.attachment.isNotEmpty()
                else -> true
            }
            if (selected?.text in listOf("yes","scope_no","no") && entry.note.isBlank() &&
                (selected?.text != "yes" || entry.attachment.isEmpty())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(str(if (selected?.text == "yes") R.string.audit_proof else R.string.note_required_for_decision),
                        Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { noteFocus.requestFocus() }) { Text(str(R.string.audit_focus_note)) }
                }
            }
            val changed = editingIndex == null || entry != baselineEntry || archiveState.draftChoiceText != baselineChoice
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (editingIndex != null) {
                    TextButton(
                        enabled = !archiveState.busy,
                        modifier = Modifier.heightIn(min = 52.dp),
                        onClick = { cancelEditConfirm = true },
                    ) { Text(str(R.string.cancel_edit)) }
                }
                Button(
                    enabled = ready && changed && !archiveState.busy,
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                    onClick = {
                        if (archiveState.inlineError) {
                            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearError)
                        }
                        selected?.let { selectQuestionChoice(it, entry) }
                    },
                ) {
                    Text(str(if (archiveState.inlineError) R.string.retry_save else R.string.save_and_continue))
                }
            }
        }
        }
    }
}

@Composable
private fun DiscardEditConfirmation(dismiss: () -> Unit, confirm: () -> Unit) {
    val closeLabel = str(R.string.close)
    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(12.dp).size(28.dp),
                        )
                    }
                    Text(
                        str(R.string.discard_edit_confirmation_title),
                        Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    IconButton(
                        onClick = dismiss,
                        modifier = Modifier.semantics { contentDescription = closeLabel },
                    ) {
                        Text("×", style = MaterialTheme.typography.headlineMedium)
                    }
                }
                Text(str(R.string.discard_edit_prompt), style = MaterialTheme.typography.bodyLarge)
                Button(
                    onClick = { dismiss(); confirm() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text(str(R.string.discard_changes))
                }
                TextButton(
                    onClick = dismiss,
                    modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp),
                ) { Text(str(R.string.keep_editing)) }
            }
        }
    }
}

private fun replayCompatibleAnswers(
    tree: AuditorTree,
    oldPath: List<String>,
    editPath: List<String>,
    selected: Option,
    editedEntry: AnnotationEntry,
    oldAnnotations: Map<String, AnnotationEntry>,
): Pair<List<String>, Map<String, AnnotationEntry>> {
    val editedNodeId = editPath.last()
    val nextPath = (editPath + selected.next).toMutableList()
    val nextAnnotations = oldAnnotations.filterKeys { it in editPath }.toMutableMap().apply { put(editedNodeId, editedEntry) }
    val remaining = oldPath.zipWithNext().filter { (from, _) -> from != editedNodeId && oldPath.indexOf(from) > editPath.lastIndex }
        .toMutableList()
    var nodeId = selected.next
    while (tree.nodes[nodeId] is QuestionNode) {
        val nextQuestion = tree.nodes[nodeId] as QuestionNode
        val match = remaining.firstOrNull { (oldNodeId, oldNext) ->
            val oldQuestion = tree.nodes[oldNodeId] as? QuestionNode
            oldNodeId == nodeId || (oldQuestion?.text == nextQuestion.text && oldQuestion.evidence == nextQuestion.evidence &&
                nextQuestion.options.any { fresh ->
                    val prior = oldQuestion.options.firstOrNull { it.next == oldNext }
                    prior != null && prior.text == fresh.text && prior.reviewNote == fresh.reviewNote
                })
        } ?: break
        val (oldNodeId, oldNext) = match
        val oldQuestion = tree.nodes[oldNodeId] as? QuestionNode ?: break
        val oldChoice = oldQuestion.options.firstOrNull { it.next == oldNext } ?: break
        val newChoice = nextQuestion.options.firstOrNull { it.text == oldChoice.text && it.reviewNote == oldChoice.reviewNote } ?: break
        nextAnnotations[nodeId] = oldAnnotations[oldNodeId]?.let { saved ->
            if (newChoice.text == "no") saved else saved.copy(severity = "")
        } ?: AnnotationEntry("")
        remaining.remove(match)
        nextPath.add(newChoice.next)
        nodeId = newChoice.next
    }
    return nextPath to nextAnnotations.filterKeys { it in nextPath }
}

@Composable
private fun Question(
    node: QuestionNode,
    archive: ArchiveViewModel,
    auditId: String,
    treeId: String,
    nodeId: String,
    editing: Boolean,
    baselineEntry: AnnotationEntry,
    baselineChoice: String?,
    noteFocus: FocusRequester,
    showSaveAction: Boolean = true,
    select: (Option, AnnotationEntry) -> Unit,
) {
    val archiveState by archive.uiState.collectAsStateWithLifecycle()
    val entry = archiveState.draft
    val selectedOption = node.options.firstOrNull { it.text == archiveState.draftChoiceText }
    val noteRequired = selectedOption?.text == "no" || selectedOption?.text == "scope_no"
    val attachmentOrNoteRequired = selectedOption?.text == "yes"
    val missingRequiredEvidence = (noteRequired && entry.note.isBlank()) ||
        (attachmentOrNoteRequired && entry.note.isBlank() && entry.attachment.isBlank())
    val missingSeverity = selectedOption?.text == "no" && entry.severity !in severities
    val picker = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) archive.attach(uri, auditId, treeId, nodeId)
        else archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ShowNotice(R.string.file_selection_cancelled))
    }
    val updateDraft: (AnnotationEntry) -> Unit = { updated ->
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.DraftChanged(updated))
        archive.records?.firstOrNull { it.id == auditId }?.let {
            archive.persistDraft(it, treeId, nodeId, updated, archiveState.draftChoiceText)
        }
    }
    val chooseOption: (String?, AnnotationEntry) -> Unit = { choice, selectedEntry ->
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.DraftChoiceChanged(choice))
        archive.records?.firstOrNull { it.id == auditId }?.let { archive.persistDraft(it, treeId, nodeId, selectedEntry, choice) }
    }
    var grading by rememberSaveable { mutableStateOf(false) }
    val closeLabel = str(R.string.close)
    val cancelGrading = {
        grading = false
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ShowNotice(R.string.severity_selection_cancelled))
    }
    Text(str(labelId(node.text)), style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.semantics { heading() })
    AuditHint(str(R.string.guide), str(labelId(node.evidence)), Icons.Outlined.MenuBook)
    OutlinedTextField(entry.note, { value ->
        updateDraft(entry.copy(note = value.take(1000)))
    },
        enabled = !archiveState.busy, modifier = Modifier.fillMaxWidth().focusRequester(noteFocus), minLines = 3, maxLines = 5, isError = missingRequiredEvidence,
        placeholder = { Text(str(R.string.audit_note_hint)) },
        label = { Text(str(R.string.note)) }, trailingIcon = { Text("${entry.note.length}/1000", Modifier.padding(end = 8.dp), style = MaterialTheme.typography.labelSmall) }, supportingText = {
            val hasValidationError = missingRequiredEvidence || missingSeverity
            Text(str(when {
                missingSeverity -> R.string.severity_required
                else -> R.string.safe_note
            }), modifier = Modifier.semantics {
                if (hasValidationError) liveRegion = LiveRegionMode.Assertive
            }, color = if (hasValidationError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        })
    if (archiveState.inlineError && archiveState.error != null) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                str(archiveState.error ?: R.string.save_error),
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Assertive },
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    if (entry.attachment.isEmpty()) {
        OutlinedButton(modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !archiveState.busy, onClick = { picker.launch(arrayOf("*/*")) }) {
            Icon(Icons.Outlined.AttachFile, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(str(R.string.attach))
        }
    } else {
        Text(str(R.string.hash_label, entry.sha256), style = MaterialTheme.typography.bodySmall)
        TextButton(
            enabled = !archiveState.busy,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            onClick = {
                updateDraft(entry.copy(attachment = "", sha256 = ""))
                archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ShowNotice(R.string.evidence_removed))
            },
        ) { Text(str(R.string.remove)) }
    }
    Text(str(R.string.audit_decision), style = MaterialTheme.typography.titleMedium)
    if (selectedOption == null) {
        Text(
            str(R.string.select_decision_required),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    OutlinedCard(Modifier.fillMaxWidth().semantics { selectableGroup() }) {
        node.options.forEachIndexed { index, option ->
            val picked = archiveState.draftChoiceText == option.text
            val dark = MaterialTheme.colorScheme.background.luminance() < 0.35f
            val tint = when (option.text) {
                "yes" -> if (dark) Color(0xFF8DD6B8) else Color(0xFF176144)
                "no" -> MaterialTheme.colorScheme.error
                "unsure", "scope_unknown" -> if (dark) Color(0xFFF6C770) else Color(0xFF855200)
                else -> MaterialTheme.colorScheme.primary
            }
            val icon = when (index) {
                0 -> Icons.Outlined.CheckCircle
                1 -> Icons.Outlined.ErrorOutline
                else -> Icons.Outlined.HelpOutline
            }
            if (index > 0) HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    .background(if (picked) tint.copy(alpha = .09f) else MaterialTheme.colorScheme.surface)
                    .selectable(selected = picked, enabled = !archiveState.busy, role = Role.RadioButton) {
                        if (!picked) {
                            val next = if (option.text == "no") entry else entry.copy(severity = "")
                            updateDraft(next)
                            chooseOption(option.text, next)
                        }
                        if (option.text == "no") grading = true
                    }.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
                val label = str(labelId(option.text))
                Text(if (picked && option.text == "no" && entry.severity in severities)
                    "$label · ${str(labelId(entry.severity))}" else label,
                    Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = tint)
                Icon(if (picked) Icons.Outlined.Check else Icons.Outlined.ChevronRight, null,
                    tint = tint, modifier = Modifier.size(18.dp))
            }
        }
    }
    val ready = selectedOption != null && when (selectedOption.text) {
        "scope_no", "no" -> entry.note.isNotBlank() && (selectedOption.text != "no" || entry.severity in severities)
        "yes" -> entry.note.isNotBlank() || entry.attachment.isNotEmpty()
        else -> true
    }
    val changed = !editing || entry != baselineEntry || archiveState.draftChoiceText != baselineChoice
    if (showSaveAction) Button(enabled = ready && changed && !archiveState.busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), onClick = {
            selectedOption?.let { select(it, entry) }
        }) { Text(str(R.string.save_and_continue)) }
    if (archiveState.draftChoiceText != null) {
        TextButton(enabled = !archiveState.busy, onClick = { chooseOption(null, entry) }) { Text(str(R.string.clear_selection)) }
    }
    if (grading) {
        Dialog(
            onDismissRequest = cancelGrading,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
            ) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer) {
                            Icon(
                                Icons.Outlined.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(12.dp).size(28.dp),
                            )
                        }
                        Text(
                            str(R.string.severity_picker_title),
                            Modifier.weight(1f).semantics { heading() },
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        IconButton(onClick = cancelGrading, modifier = Modifier.semantics {
                            contentDescription = closeLabel
                        }) { Text("×", style = MaterialTheme.typography.headlineMedium) }
                    }
                    Text(str(R.string.severity_help), style = MaterialTheme.typography.bodyLarge)
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column {
                            severities.forEachIndexed { index, level ->
                                val selected = entry.severity == level
                                TextButton(
                                    onClick = {
                                        grading = false
                                        val selectedEntry = entry.copy(severity = level)
                                        updateDraft(selectedEntry)
                                        chooseOption("no", selectedEntry)
                                    },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    ),
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                                    ) {
                                        Text(
                                            "▂".repeat(index + 1),
                                            color = MaterialTheme.colorScheme.primary,
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        Text(str(labelId(level)), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                        if (selected) Text("✓", style = MaterialTheme.typography.titleMedium)
                                    }
                                }
                                if (index < severities.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                    TextButton(
                        onClick = cancelGrading,
                        modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp),
                    ) { Text(str(R.string.cancel)) }
                }
            }
        }
    }
}

@Composable
private fun Attachment(entry: AnnotationEntry, archive: ArchiveViewModel) {
    var confirm by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { archive.export(it, false) }
    Text(str(R.string.hash_label, entry.sha256), style = MaterialTheme.typography.bodySmall)
    TextButton(enabled = !archive.busy, onClick = { confirm = true }) { Text(str(R.string.save_file)) }
    if (confirm) Confirm(R.string.save_file, R.string.file_warning, { confirm = false }) {
        archive.prepareAttachment(entry)
        picker.launch("${entry.sha256}.bin")
    }
}
