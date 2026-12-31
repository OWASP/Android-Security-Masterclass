package com.hasantuncay.mobsec.auditor

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hasantuncay.mobsec.auditor.domain.status
import com.hasantuncay.mobsec.auditor.domain.summary
import com.hasantuncay.mobsec.core.auditor.models.AnnotationEntry
import com.hasantuncay.mobsec.core.auditor.data.StorageAuditorTrees
import com.hasantuncay.mobsec.core.auditor.models.AuditRecord
import com.hasantuncay.mobsec.common.models.DashboardRegistry
import com.hasantuncay.mobsec.common.R as CommonR
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

@Composable
internal fun Confirm(label: Int, explanation: Int, dismiss: () -> Unit, confirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        text = { Text(str(explanation)) },
        confirmButton = { TextButton(onClick = { dismiss(); confirm() }) { Text(str(label)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(str(R.string.cancel)) } }
    )
}

@Composable
fun AuditorApp(archive: ArchiveViewModel = viewModel(), onAppearance: () -> Unit) {
    val screenState by archive.uiState.collectAsState()
    val records = screenState.records
    val selected = screenState.activeAuditId
    val section = screenState.activeTreeId
    val audit = records?.firstOrNull { it.id == selected }
    val tree = section?.let(StorageAuditorTrees::getTree)
    val draft = archive.draft
    LaunchedEffect(selected, section, draft) {
        val active = audit
        val activeTree = tree
        val activeNode = if (active != null && activeTree != null) active.sessions[activeTree.id]?.path?.lastOrNull() ?: activeTree.startNode else null
        if (active != null && activeTree != null && activeNode != null && (draft.note.isNotEmpty() || draft.attachment.isNotEmpty() || draft.severity.isNotEmpty())) {
            delay(350)
            archive.persistDraft(active, activeTree.id, activeNode, draft)
        }
    }
    val back = {
        if (!archive.busy) {
            if (section != null) archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(selected, null))
            else archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(null, null))
        }
    }
    LaunchedEffect(selected) { AuditSessionAggregator.clearSessions() }
    BackHandler(enabled = selected != null || archive.busy, onBack = back)
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (audit != null) TextButton(enabled = !archive.busy, onClick = back) { Text(str(R.string.back)) }
            Text(str(when {
                tree != null -> labelId(tree.title)
                audit != null -> R.string.dashboard
                else -> R.string.archive
            }), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(vertical = 14.dp))
            if (audit == null) {
                TextButton(onClick = onAppearance) { Text(str(R.string.appearance)) }
            }
        }
        if (archive.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        when {
            records == null -> {
                if (archive.busy) Text(str(R.string.loading))
                else Button(onClick = archive::reload) { Text(str(R.string.retry)) }
            }
            audit == null -> ArchiveList(records, archive) { id ->
                val savedTree = if (screenState.activeAuditId == id) screenState.activeTreeId else null
                archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(id, savedTree))
            }
            tree == null -> Dashboard(audit, archive, back) { treeId ->
                archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(audit.id, treeId))
            }
            else -> key(audit.id, tree.id) { SectionScreen(audit, tree, archive, back) }
        }
    }
    screenState.error?.let {
        AlertDialog(onDismissRequest = { archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearError) }, text = { Text(str(it)) },
            confirmButton = { TextButton(onClick = { archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearError) }) { Text(str(R.string.close)) } })
    }
}

@Composable
private fun ArchiveList(records: List<AuditRecord>, archive: ArchiveViewModel, open: (String) -> Unit) {
    var creating by rememberSaveable { mutableStateOf(false) }
    if (creating) {
        var target by remember { mutableStateOf("") }
        var reviewer by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!archive.busy) creating = false },
            title = { Text(str(R.string.new_audit)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(target, { target = it.take(150) }, singleLine = true, label = { Text(str(R.string.target)) })
                    OutlinedTextField(reviewer, { reviewer = it.take(80) }, singleLine = true, label = { Text(str(R.string.reviewer)) })
                }
            },
            confirmButton = {
                Button(enabled = !archive.busy && target.isNotBlank() && reviewer.isNotBlank(),
                    onClick = { archive.create(target, reviewer) { creating = false; open(it) } }) {
                    Text(str(R.string.begin))
                }
            },
            dismissButton = { TextButton(enabled = !archive.busy, onClick = { creating = false }) { Text(str(R.string.cancel)) } }
        )
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text(str(R.string.archive_note), style = MaterialTheme.typography.bodyMedium) }
        item { Button(onClick = { creating = true }, modifier = Modifier.fillMaxWidth()) { Text(str(R.string.new_audit)) } }
        items(records, key = { it.id }) { record ->
            OutlinedCard(onClick = { open(record.id) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(record.target, style = MaterialTheme.typography.titleMedium)
                    Text(str(R.string.record_metadata, record.reviewer, DateFormat.getDateTimeInstance().format(Date(record.createdAt))))
                    Text(record.id, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun Dashboard(audit: AuditRecord, archive: ArchiveViewModel, back: () -> Unit, select: (String) -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }
    var export by remember { mutableStateOf(false) }
    var query by rememberSaveable(audit.id) { mutableStateOf("") }
    var expanded by rememberSaveable(audit.id) { mutableIntStateOf(CommonR.string.masvs_storage) }
    val picker = rememberLauncherForActivityResult(CreateDocument("text/markdown")) { archive.export(it, true) }
    if (export) Confirm(R.string.export, R.string.export_note, { export = false }) {
        archive.prepareReport(audit)
        picker.launch("MASVS-${audit.id}.md")
    }
    if (confirmDelete) Confirm(R.string.delete_audit, R.string.delete_prompt, { confirmDelete = false }) {
        archive.delete(audit.id) { back() }
    }
    val trees = StorageAuditorTrees.allStorageTrees
    val context = LocalContext.current
    val normalizedQuery = query.trim().lowercase()
    val categories = DashboardRegistry.categories.mapNotNull { category ->
        val matching = category.items.filter { item ->
            normalizedQuery.isEmpty() || item.meta.masweId.lowercase().contains(normalizedQuery) ||
                context.getString(item.meta.titleRes).lowercase().contains(normalizedQuery) ||
                context.getString(category.titleRes).lowercase().contains(normalizedQuery)
        }
        if (matching.isEmpty()) null else category to matching
    }
    val (resolved, counts) = remember(audit) { audit.summary() }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
        item {
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(audit.target, style = MaterialTheme.typography.titleMedium)
                    Text(audit.reviewer)
                    Text(str(R.string.progress, resolved, trees.size))
                    LinearProgressIndicator(progress = { resolved.toFloat() / trees.size }, modifier = Modifier.fillMaxWidth())
                    Text(str(R.string.control_counts), style = MaterialTheme.typography.labelMedium)
                    for (pair in listOf(listOf("pass", "fail"), listOf("warning", "info"))) {
                        Row {
                            pair.forEach { key ->
                                Text(str(R.string.count_label, str(labelId(key)), counts[key] ?: 0), Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    Button(enabled = !archive.busy, onClick = { export = true }) { Text(str(R.string.export)) }
                }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(100) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(str(R.string.search_topics)) },
                placeholder = { Text(str(R.string.search_topics_hint)) },
            )
        }
        if (categories.isEmpty()) {
            item { Text(str(R.string.no_topics_found), Modifier.padding(vertical = 16.dp)) }
        }
        categories.forEach { (category, matchingItems) ->
            val activeCount = category.items.count { StorageAuditorTrees.getTree(it.meta.masweId) != null }
            val completedCount = category.items.count { item ->
                val tree = StorageAuditorTrees.getTree(item.meta.masweId) ?: return@count false
                tree.status(audit.sessions[tree.id]) in setOf("pass", "fail", "warning", "info")
            }
            item(key = "category-${category.titleRes}") {
                OutlinedCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { expanded = if (expanded == category.titleRes) 0 else category.titleRes },
                ) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(str(category.titleRes), style = MaterialTheme.typography.titleMedium)
                            Text(str(R.string.category_progress, completedCount, category.items.size, activeCount),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(if (expanded == category.titleRes || normalizedQuery.isNotEmpty()) "−" else "+",
                            style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
            if (expanded == category.titleRes || normalizedQuery.isNotEmpty()) {
                items(matchingItems, key = { "${category.titleRes}-${it.meta.masweId}" }) { item ->
                    val tree = StorageAuditorTrees.getTree(item.meta.masweId)
                    val status = tree?.status(audit.sessions[tree.id])
                    OutlinedCard(
                        enabled = !archive.busy && tree != null,
                        onClick = { tree?.let { select(it.id) } },
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.meta.masweId, style = MaterialTheme.typography.labelMedium)
                            Text(str(item.meta.titleRes), style = MaterialTheme.typography.titleSmall)
                            Text(
                                str(if (status == null) R.string.topic_not_enabled else labelId(status)),
                                color = if (status == null) MaterialTheme.colorScheme.onSurfaceVariant else when (status) {
                                    "fail" -> MaterialTheme.colorScheme.error
                                    "pending" -> MaterialTheme.colorScheme.onSurfaceVariant
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
        item { TextButton(enabled = !archive.busy, onClick = { confirmDelete = true }) { Text(str(R.string.delete_audit)) } }
    }
}
