package com.hasantuncay.mobsec.auditor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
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
        explanationArgs = listOf(tree.id.uppercase())) {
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
    if (branchChangeConfirm) {
        Confirm(R.string.save_changes, R.string.branch_change_prompt, { branchChangeConfirm = false; pendingChoice = null },
            explanationArgs = listOf(tree.id.uppercase(), pendingChoice?.let { pending ->
                val editPath = editingIndex?.takeIf { it in path.indices }?.let { path.take(it + 1) } ?: path
                (path.size - replayCompatibleAnswers(tree, path, editPath, pending.first, pending.second, notes).first.size)
                    .coerceAtLeast(0)
            } ?: 0)) {
            branchChangeConfirm = false
            pendingChoice?.let { commitChoice(it.first, it.second) }
            pendingChoice = null
        }
    }
    val selectQuestionChoice: (Option, AnnotationEntry) -> Unit = { option, entry ->
        val editPath = editingIndex?.takeIf { it in path.indices }?.let { path.take(it + 1) } ?: path
        val branchChanged = editingIndex != null && path.getOrNull(editPath.lastIndex + 1) != option.next
        if (branchChanged) {
            pendingChoice = option to entry
            branchChangeConfirm = true
        } else commitChoice(option, entry)
    }
    key(nodeId) {
        Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val handler = LocalUriHandler.current
            TextButton(onClick = {
                runCatching { handler.openUri("https://mas.owasp.org/MASWE/MASVS-STORAGE/${tree.id.uppercase()}/") }
                    .onFailure { archive.message = R.string.link_error }
            }) { Text(if (state is AuditorUiState.Result) tree.id.uppercase() else str(R.string.step, tree.id.uppercase(), path.size)) }
            when (val current = state) {
                is AuditorUiState.Question -> Question(
                    current.node, archive, audit.id, tree.id, nodeId,
                    editing = editingIndex != null, baselineEntry = baselineEntry, baselineChoice = baselineChoice,
                    showSaveAction = false,
                ) { option, entry -> selectQuestionChoice(option, entry) }
                is AuditorUiState.Result -> {
                    StatusBadge(current.node.status)
                    Text(str(labelId(current.node.status)), style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() })
                    Text(str(labelId(current.node.detail)))
                    Button(enabled = !archive.busy, onClick = back) { Text(str(R.string.menu)) }
                    stored?.answers(tree)?.forEachIndexed { index, answer ->
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(str(R.string.question_label, index, str(labelId(answer.question.text))), style = MaterialTheme.typography.titleMedium)
                                val option = answer.choice
                                val entry = answer.evidence
                                Text(str(labelId(if (option.text == "unsure") "warning" else option.text)))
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
        (state as? AuditorUiState.Question)?.let { questionState ->
            val selected = questionState.node.options.firstOrNull { it.text == archiveState.draftChoiceText }
            val entry = archiveState.draft
            val ready = selected != null && when (selected.text) {
                "scope_no", "no" -> entry.note.isNotBlank() && (selected.text != "no" || entry.severity in severities)
                "yes" -> entry.note.isNotBlank() || entry.attachment.isNotEmpty()
                else -> true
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
    var grading by remember { mutableStateOf(false) }
    val closeLabel = str(R.string.close)
    val cancelGrading = {
        grading = false
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ShowNotice(R.string.severity_selection_cancelled))
    }
    Text(str(labelId(node.text)), style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.semantics { heading() })
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(str(R.string.guide), style = MaterialTheme.typography.titleSmall)
            Text(str(labelId(node.evidence)))
        }
    }
    OutlinedTextField(entry.note, { value ->
        updateDraft(entry.copy(note = value.take(1000)))
    },
        enabled = !archiveState.busy, modifier = Modifier.fillMaxWidth(), maxLines = 5, isError = missingRequiredEvidence,
        label = { Text(str(R.string.note)) }, supportingText = {
            val hasValidationError = missingRequiredEvidence || missingSeverity
            Text(str(when {
                missingRequiredEvidence -> R.string.note_required_for_decision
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
        OutlinedButton(enabled = !archiveState.busy, onClick = { picker.launch(arrayOf("*/*")) }) { Text(str(R.string.attach)) }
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
    Text(str(R.string.required), style = MaterialTheme.typography.bodySmall)
    if (selectedOption == null) {
        Text(
            str(R.string.select_decision_required),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Column(
        modifier = Modifier.fillMaxWidth().semantics { selectableGroup() },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        node.options.forEach { option ->
            val picked = archiveState.draftChoiceText == option.text
            val optionLabel = str(labelId(option.text))
            val findingLabel = if (option.text == "no" && entry.severity in severities) {
                "$optionLabel · ${str(labelId(entry.severity))}"
            } else optionLabel
            val label = if (picked) "✓  $findingLabel" else optionLabel
            if (picked) {
                val selectedColor = when (option.text) {
                    "yes" -> if (MaterialTheme.colorScheme.background.luminance() < 0.35f) Color(0xFF8DD6B8) else Color(0xFF176144)
                    "no" -> MaterialTheme.colorScheme.error
                    "unsure", "scope_unknown" -> if (MaterialTheme.colorScheme.background.luminance() < 0.35f) Color(0xFFF6C770) else Color(0xFF855200)
                    else -> MaterialTheme.colorScheme.primary
                }
                val selectedContent = if (selectedColor.luminance() > 0.52f) Color(0xFF102329) else Color.White
                Button(enabled = !archiveState.busy, modifier = Modifier.fillMaxWidth().semantics {
                    role = Role.RadioButton
                    selected = true
                },
                    colors = ButtonDefaults.buttonColors(containerColor = selectedColor, contentColor = selectedContent), onClick = {
                    if (option.text == "no") grading = true
                }) { Text(label) }
            } else {
                OutlinedButton(enabled = !archiveState.busy, modifier = Modifier.fillMaxWidth().semantics {
                    role = Role.RadioButton
                    selected = false
                }, onClick = {
                    val selectedEntry = if (option.text == "no") entry else entry.copy(severity = "")
                    updateDraft(selectedEntry)
                    chooseOption(option.text, selectedEntry)
                    if (option.text == "no") grading = true
                }) { Text(label) }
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
