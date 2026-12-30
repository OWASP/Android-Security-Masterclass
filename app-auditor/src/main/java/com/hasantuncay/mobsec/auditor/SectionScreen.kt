package com.hasantuncay.mobsec.auditor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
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
    val nodeId = path.last()
    val state by vm.uiState.collectAsState()
    var reset by remember { mutableStateOf(false) }
    LaunchedEffect(audit.id, tree.id) {
        vm.loadTree(tree.id, path)
        if (archive.draft == AnnotationEntry("")) archive.draft = notes[nodeId] ?: AnnotationEntry("")
    }

    if (vm.currentMasweId != tree.id || vm.currentNodeId != nodeId) {
        LinearProgressIndicator()
        return
    }
    if (reset) Confirm(R.string.restart, R.string.reset_prompt, { reset = false }) {
        archive.save(audit, tree.id, null) {
            archive.draft = AnnotationEntry("")
            vm.restart()
        }
    }
    val editPrevious = {
        val previous = path.dropLast(1)
        val revised = StoredSession(previous, System.currentTimeMillis(), notes - nodeId)
        archive.save(audit, tree.id, revised) {
            archive.draft = notes[previous.last()] ?: AnnotationEntry("")
            vm.popBackStack()
        }
    }
    key(nodeId) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val handler = LocalUriHandler.current
            TextButton(onClick = {
                runCatching { handler.openUri("https://mas.owasp.org/MASWE/MASVS-STORAGE/${tree.id.uppercase()}/") }
                    .onFailure { archive.message = R.string.link_error }
            }) { Text(if (state is AuditorUiState.Result) tree.id.uppercase() else str(R.string.step, tree.id.uppercase(), path.size)) }
            when (val current = state) {
                is AuditorUiState.Question -> Question(current.node, archive) { option, entry ->
                    val next = StoredSession(path + option.next, System.currentTimeMillis(), notes + (nodeId to entry))
                    archive.save(audit, tree.id, next) {
                        archive.draft = AnnotationEntry("")
                        vm.selectOption(option)
                    }
                }
                is AuditorUiState.Result -> {
                    Text(str(labelId(current.node.status)), style = MaterialTheme.typography.headlineSmall)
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
                            }
                        }
                    }
                }
                AuditorUiState.Loading -> LinearProgressIndicator()
                else -> Text(str(R.string.invalid))
            }
            if (path.size > 1) {
                OutlinedButton(enabled = !archive.busy, onClick = editPrevious) { Text(str(R.string.previous)) }
                TextButton(enabled = !archive.busy, onClick = { reset = true }) { Text(str(R.string.restart)) }
            }
        }
    }
}

@Composable
private fun Question(node: QuestionNode, archive: ArchiveViewModel, select: (Option, AnnotationEntry) -> Unit) {
    val entry = archive.draft
    val picker = rememberLauncherForActivityResult(OpenDocument()) { uri -> uri?.let(archive::attach) }
    var grading by remember { mutableStateOf(false) }
    Text(str(labelId(node.text)), style = MaterialTheme.typography.titleLarge)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(str(R.string.guide), style = MaterialTheme.typography.titleSmall)
            Text(str(labelId(node.evidence)))
        }
    }
    OutlinedTextField(entry.note, { archive.draft = entry.copy(note = it.take(1000)) },
        enabled = !archive.busy, modifier = Modifier.fillMaxWidth(), maxLines = 5,
        label = { Text(str(R.string.note)) }, supportingText = { Text(str(R.string.safe_note)) })
    if (entry.attachment.isEmpty()) {
        OutlinedButton(enabled = !archive.busy, onClick = { picker.launch(arrayOf("*/*")) }) { Text(str(R.string.attach)) }
    } else {
        Text(str(R.string.hash_label, entry.sha256), style = MaterialTheme.typography.bodySmall)
        TextButton(enabled = !archive.busy, onClick = {
            archive.draft = entry.copy(attachment = "", sha256 = "")
        }) { Text(str(R.string.remove)) }
    }
    Text(str(R.string.required), style = MaterialTheme.typography.bodySmall)
    node.options.forEach { option ->
        val ready = when (option.text) {
            "scope_no", "no" -> entry.note.isNotBlank()
            "yes" -> entry.note.isNotBlank() || entry.attachment.isNotEmpty()
            else -> true
        }
        Button(enabled = ready && !archive.busy, modifier = Modifier.fillMaxWidth(), onClick = {
            if (option.text == "no") grading = true else select(option, entry.copy(severity = ""))
        }) { Text(str(labelId(option.text))) }
    }
    if (grading) {
        AlertDialog(onDismissRequest = { grading = false },
            title = { Text(str(R.string.severity)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(str(R.string.severity_help))
                    severities.forEach { level ->
                        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                            grading = false
                            select(node.options.single { it.text == "no" }, entry.copy(severity = level))
                        }) { Text(str(labelId(level))) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { grading = false }) { Text(str(R.string.cancel)) } })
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
