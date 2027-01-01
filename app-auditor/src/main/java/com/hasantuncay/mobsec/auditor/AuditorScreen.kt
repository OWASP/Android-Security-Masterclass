package com.hasantuncay.mobsec.auditor

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.RestartAlt
import com.hasantuncay.mobsec.auditor.domain.answers
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import com.hasantuncay.mobsec.auditor.domain.status
import com.hasantuncay.mobsec.auditor.domain.summary
import com.hasantuncay.mobsec.core.auditor.models.AnnotationEntry
import com.hasantuncay.mobsec.core.auditor.data.StorageAuditorTrees
import com.hasantuncay.mobsec.core.auditor.models.AuditRecord
import com.hasantuncay.mobsec.common.models.DashboardRegistry
import com.hasantuncay.mobsec.common.models.MasweItemData
import com.hasantuncay.mobsec.common.R as CommonR
import java.text.DateFormat
import java.util.Date

@Composable
internal fun Confirm(
    label: Int,
    explanation: Int,
    dismiss: () -> Unit,
    destructive: Boolean = false,
    explanationArgs: List<Any> = emptyList(),
    contextLabel: String? = null,
    subject: @Composable () -> Unit = {},
    title: Int = label,
    confirmLabel: Int = label,
    confirm: () -> Unit,
) {
    val icon = when {
        label == R.string.audit_change_scope -> Icons.Outlined.WarningAmber
        label == R.string.restart -> Icons.Outlined.RestartAlt
        destructive -> Icons.Outlined.DeleteOutline
        else -> Icons.Outlined.FileDownload
    }
    AuditPrompt(
        onDismissRequest = dismiss,
        title = { DialogHeading(str(title)) },
        icon = icon,
        destructive = destructive,
        text = {
            subject()
            if (label == R.string.export) {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(str(R.string.audit_markdown), style = MaterialTheme.typography.titleSmall)
                        Text("MASVS-STORAGE · .md", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            contextLabel?.let {
                Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(12.dp)) {
                    Text(it, Modifier.padding(12.dp), style = MaterialTheme.typography.titleSmall)
                }
            }
            Text(if (explanationArgs.isEmpty()) str(explanation) else str(explanation, *explanationArgs.toTypedArray()))
        },
        confirmButton = {
            Button(
                onClick = { confirm(); dismiss() },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                colors = if (destructive) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    else ButtonDefaults.buttonColors(),
            ) {
                Icon(icon, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(str(confirmLabel))
            }
        },
        dismissButton = { TextButton(onClick = dismiss, modifier = Modifier.fillMaxWidth()) { Text(str(R.string.cancel)) } },
    )
}

@Composable
private fun AuditPrompt(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Outlined.Edit,
    destructive: Boolean = false,
) {
    Dialog(onDismissRequest, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            Modifier.widthIn(max = 500.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.background,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                        Icon(icon, null, Modifier.padding(10.dp).size(20.dp),
                            tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    }
                    Box(Modifier.weight(1f)) { ProvideTextStyle(MaterialTheme.typography.titleLarge, title) }
                    IconButton(onClick = onDismissRequest) {
                        Icon(Icons.Outlined.Close, str(R.string.close))
                    }
                }
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) { text() }
                confirmButton()
                dismissButton()
            }
        }
    }
}

@Composable
private fun AuditFailure(message: Int, dismiss: (() -> Unit)? = null) {
    Surface(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Assertive },
        shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
            Text(str(message), Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
            if (dismiss != null) TextButton(onClick = dismiss) { Text(str(R.string.close)) }
        }
    }
}

@Composable
internal fun DialogHeading(text: String) {
    Text(text, modifier = Modifier.semantics { heading() })
}

@Composable
internal fun AuditorApp(archive: ArchiveViewModel = viewModel(), palette: AuditPalette = AuditPalette.ORIGINAL, onAppearance: () -> Unit) {
    val screenState by archive.uiState.collectAsStateWithLifecycle()
    val archiveListState = rememberLazyListState()
    val dashboardListState = rememberSaveable(screenState.activeAuditId, saver = LazyListState.Saver) { LazyListState() }
    val searchListState = rememberSaveable(screenState.searchOpen, saver = LazyListState.Saver) { LazyListState() }
    val categoryListState = rememberSaveable(screenState.activeCategoryId, saver = LazyListState.Saver) { LazyListState() }
    val records = screenState.records
    val selected = screenState.activeAuditId
    val section = screenState.activeTreeId
    val resources = LocalContext.current.resources
    val activeCategory = screenState.activeCategoryId?.let { key ->
        DashboardRegistry.categories.firstOrNull { category ->
            resources.getResourceEntryName(category.titleRes) == key
        }
    }
    val audit = records?.firstOrNull { it.id == selected }
    val tree = section?.let(StorageAuditorTrees::getTree)
    val incompatibleTopic = selected != null && section != null &&
        screenState.incompatibleTopics[selected]?.contains(section) == true
    val moreActionsDescription = str(R.string.more_actions)
    val backDescription = str(R.string.back)
    val draft = archive.draft
    val session = audit?.sessions?.get(section)
    val currentNode = session?.path?.lastOrNull()
    val editing = screenState.draftNodeId != null && currentNode != null && screenState.draftNodeId != currentNode
    var leavePrompt by rememberSaveable { mutableStateOf(false) }
    var dashboardMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var catalogSampleRequested by rememberSaveable { mutableStateOf(false) }
    var editDetailsRequested by rememberSaveable { mutableStateOf(false) }
    var recordDetailsRequested by rememberSaveable { mutableStateOf(false) }
    val lifecycleOwner = LocalContext.current as LifecycleOwner
    val currentAudit by rememberUpdatedState(audit)
    val currentTree by rememberUpdatedState(tree)
    val currentDraft by rememberUpdatedState(draft)
    val currentDraftChoice by rememberUpdatedState(screenState.draftChoiceText)
    val currentDraftNodeId by rememberUpdatedState(screenState.draftNodeId)
    DisposableEffect(lifecycleOwner, archive) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val activeAudit = currentAudit
                val activeTree = currentTree
                val activeNode = currentDraftNodeId ?: activeAudit?.let { a -> activeTree?.let { t ->
                    a.sessions[t.id]?.path?.lastOrNull() ?: t.startNode
                } }
                if (activeAudit != null && activeTree != null && activeNode != null &&
                    (currentDraft.note.isNotEmpty() || currentDraft.attachment.isNotEmpty() || currentDraft.severity.isNotEmpty() || currentDraftChoice != null)) {
                    archive.persistDraft(activeAudit, activeTree.id, activeNode, currentDraft)
                }
                archive.flushPendingDrafts()
                archive.flushCreateDraft()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(screenState.notice) {
        if (screenState.notice != null && screenState.notice != R.string.export_cancelled &&
            screenState.notice != R.string.file_selection_cancelled
        ) {
            delay(3_000)
            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ShowNotice(null))
        }
    }
    val performBack = {
        if (!archive.busy) {
            if (section != null) {
                if (incompatibleTopic) archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearRecoveryNotice)
                archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(selected, null))
            }
            else if (screenState.activeCategoryId != null) archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveCategory(null))
            else if (screenState.searchOpen) archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetSearchOpen(false))
            else archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(null, null))
        }
    }
    val back = {
        if (!archive.busy && screenState.editDetailsOpen) {
            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.RequestCloseEditDetails)
        } else if (!archive.busy && screenState.createFormOpen) {
            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.RequestCloseCreateForm)
        } else if (!archive.busy) {
            val session = if (audit != null && section != null) audit.sessions[section] else null
            val draftNodeId = screenState.draftNodeId ?: session?.path?.lastOrNull() ?: tree?.startNode
            val committedEntry = draftNodeId?.let { session?.annotations?.get(it) } ?: AnnotationEntry("")
            val committedChoice = if (draftNodeId != null && tree != null && session != null) {
                session.path.zipWithNext().firstOrNull { it.first == draftNodeId }?.let { (from, to) ->
                    (tree.nodes[from] as? com.hasantuncay.mobsec.core.auditor.models.QuestionNode)?.options?.firstOrNull { it.next == to }?.text
                }
            } else null
            val hasSavedDraft = audit != null && section != null && draftNodeId != null &&
                screenState.answerDrafts.any { it.auditId == audit.id && it.treeId == section && it.nodeId == draftNodeId }
            val hasDraft = section != null && (hasSavedDraft || draft != committedEntry || screenState.draftChoiceText != committedChoice)
            if (hasDraft) leavePrompt = true else performBack()
        }
    }
    LaunchedEffect(selected) { AuditSessionAggregator.clearSessions() }
    BackHandler(enabled = selected != null || archive.busy || screenState.createFormOpen || screenState.editDetailsOpen, onBack = back)
    Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxHeight().widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
            val barColor = MaterialTheme.colorScheme.surface
            val divider = MaterialTheme.colorScheme.outlineVariant
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).drawBehind {
                val gutter = 16.dp.toPx()
                drawRect(barColor, androidx.compose.ui.geometry.Offset(-gutter, 0f),
                    androidx.compose.ui.geometry.Size(size.width + 2 * gutter, size.height))
                drawLine(divider, androidx.compose.ui.geometry.Offset(-gutter, size.height),
                    androidx.compose.ui.geometry.Offset(size.width + gutter, size.height), 1.dp.toPx())
            }, verticalAlignment = Alignment.CenterVertically) {
                if (audit != null) {
                    IconButton(
                        enabled = !archive.busy,
                        onClick = back,
                        modifier = Modifier.semantics { contentDescription = backDescription },
                    ) { BackGlyph() }
                } else if (screenState.createFormOpen) {
                    IconButton(
                        enabled = !archive.busy,
                        onClick = { archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.RequestCloseCreateForm) },
                        modifier = Modifier.semantics { contentDescription = backDescription },
                    ) { BackGlyph() }
                }
                else Image(
                    painter = painterResource(R.drawable.ic_audit_brand),
                    contentDescription = null,
                    modifier = Modifier.size(32.dp).padding(end = 8.dp),
                )
                Text(when {
                    tree != null -> str(when {
                        editing -> R.string.audit_editing
                        tree.nodes[currentNode] is com.hasantuncay.mobsec.core.auditor.models.ResultNode -> R.string.audit_result
                        currentNode == null || currentNode == tree.startNode -> R.string.audit_scope
                        else -> R.string.audit_evidence_title
                    })
                    activeCategory != null -> str(categoryNameRes(activeCategory.titleRes))
                    screenState.searchOpen -> str(R.string.search_topics)
                    screenState.editDetailsOpen -> str(R.string.edit_details)
                    audit != null -> str(R.string.dashboard)
                    screenState.createFormOpen -> str(R.string.new_audit)
                    else -> "MASWE Auditor"
                }, style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).padding(vertical = 14.dp).semantics { heading() })
                if (tree == null && activeCategory == null && !screenState.searchOpen && !archive.busy) LanguageButton()
                if (audit != null && screenState.editDetailsOpen) {
                    TextButton(enabled = !archive.busy, onClick = { archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.RequestCloseEditDetails) }) {
                        Text(str(R.string.cancel))
                    }
                } else if (audit == null && screenState.createFormOpen) {
                    TextButton(enabled = !archive.busy, onClick = { archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.RequestCloseCreateForm) }) {
                        Text(str(R.string.cancel))
                    }
                } else if (audit == null) {
                    TextButton(onClick = onAppearance) { Text(str(R.string.appearance)) }
                } else if (tree == null && activeCategory == null && !screenState.searchOpen) {
                    Box {
                        IconButton(onClick = { dashboardMenuExpanded = true }, modifier = Modifier.semantics {
                            contentDescription = moreActionsDescription
                        }) {
                            Text("⋮", style = MaterialTheme.typography.titleLarge)
                        }
                        DropdownMenu(expanded = dashboardMenuExpanded, onDismissRequest = { dashboardMenuExpanded = false }) {
                            DropdownMenuItem(text = { Text(str(R.string.record_details)) }, onClick = {
                                dashboardMenuExpanded = false
                                recordDetailsRequested = true
                            })
                            DropdownMenuItem(text = { Text(str(R.string.edit_details)) }, onClick = {
                                dashboardMenuExpanded = false
                                editDetailsRequested = true
                            })
                            DropdownMenuItem(text = { Text(str(R.string.new_audit)) }, onClick = {
                                dashboardMenuExpanded = false
                                archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(null, null))
                                archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.RequestCreateForm)
                            })
                            DropdownMenuItem(text = { Text(str(R.string.scale_sample_open)) }, onClick = {
                                dashboardMenuExpanded = false
                                catalogSampleRequested = true
                            })
                        }
                    }
                }
            }
            val readingArchive = archive.busy && (screenState.progressMessage == R.string.loading || records == null)
            if (readingArchive) {
                Dialog(onDismissRequest = {}) {
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) {
                        Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(str(R.string.loading), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        }
                    }
                }
            } else if (archive.busy || screenState.answerDraftWritePending) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                if (archive.busy) Text(
                    str(screenState.progressMessage ?: if (records == null) R.string.loading else R.string.saving_audit),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                else if (screenState.answerDraftWritePending) Text(str(R.string.saving_answer_draft), style = MaterialTheme.typography.labelSmall)
            }
            screenState.notice?.let { notice ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
                    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("✓", color = MaterialTheme.colorScheme.primary)
                        Text(str(notice), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSecondaryContainer)
                        TextButton(onClick = {
                            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ShowNotice(null))
                        }) { Text(str(R.string.close)) }
                    }
                }
            }
            if (screenState.draftWriteFailed) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Assertive }) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(str(R.string.draft_write_failed), Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
                        TextButton(onClick = {
                            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.RetryPendingDrafts)
                        }) { Text(str(R.string.retry)) }
                    }
                }
            }
            when {
                screenState.error == R.string.storage_error -> {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 42.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        AuditFailure(R.string.storage_error) {
                            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearError)
                        }
                        Button(onClick = archive::reload, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(str(R.string.retry))
                        }
                    }
                }
                records == null -> {
                    if (!archive.busy) Button(onClick = archive::reload) { Text(str(R.string.retry)) }
                }
                audit == null -> ArchiveList(records, archive, archiveListState) { id ->
                    val savedTree = if (screenState.activeAuditId == id) screenState.activeTreeId else null
                    archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(id, savedTree))
                }
                tree != null && incompatibleTopic -> {
                    val handler = LocalUriHandler.current
                    val topicCode = tree.id.uppercase(Locale.ROOT)
                    val referenceDescription = str(R.string.open_topic_reference, topicCode)
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        TextButton(onClick = {
                            runCatching { handler.openUri("https://mas.owasp.org/MASWE/MASVS-STORAGE/$topicCode/") }
                                .onFailure { archive.message = R.string.link_error }
                        }, contentPadding = PaddingValues(0.dp), modifier = Modifier.semantics { contentDescription = referenceDescription }) {
                            Text(topicCode, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Outlined.OpenInNew, null, Modifier.size(18.dp))
                        }
                        Text(str(labelId(tree.title)), style = MaterialTheme.typography.headlineSmall)
                        AuditFailure(R.string.incompatible_topic)
                        Button(onClick = back, enabled = !archive.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            BackGlyph(MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text(str(R.string.back_to_topics))
                        }
                    }
                }
                tree == null && activeCategory != null -> CategoryTopics(audit, activeCategory, archive, categoryListState) { treeId ->
                    archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(audit.id, treeId))
                }
                tree == null && screenState.searchOpen -> SearchTopics(audit, archive, searchListState) { treeId ->
                    archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(audit.id, treeId))
                }
                tree == null -> Dashboard(
                    audit = audit,
                    archive = archive,
                    listState = dashboardListState,
                    back = back,
                    palette = palette,
                    catalogSampleRequested = catalogSampleRequested,
                    onCatalogSampleRequestHandled = { catalogSampleRequested = false },
                    editDetailsRequested = editDetailsRequested,
                    onEditDetailsRequestHandled = { editDetailsRequested = false },
                    recordDetailsRequested = recordDetailsRequested,
                    onRecordDetailsRequestHandled = { recordDetailsRequested = false },
                    select = { treeId ->
                        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(audit.id, treeId))
                    },
                    selectCategory = { categoryId ->
                        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveCategory(categoryId))
                    },
                    openSearch = { archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetSearchOpen(true)) },
                )
                else -> key(audit.id, tree.id) { SectionScreen(audit, tree, archive, back) }
            }
        }
    }
    screenState.error?.takeUnless {
        (tree != null && screenState.inlineError) || it == R.string.storage_error ||
            (screenState.createFormOpen && it == R.string.save_error)
    }?.let { error ->
        val canRetryExport = error == R.string.file_error || error == R.string.export_failure
        val closeError = {
            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearError)
            if (canRetryExport) archive.discardPendingExport()
        }
        if (canRetryExport) {
            val reportError = error == R.string.export_failure
            AuditPrompt(
                onDismissRequest = closeError,
                title = { DialogHeading(str(if (reportError) R.string.export else R.string.save_file)) },
                icon = Icons.Outlined.FileDownload,
                text = {
                    if (reportError) {
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp)) {
                                Text(str(R.string.audit_markdown), style = MaterialTheme.typography.titleSmall)
                                Text("MASVS-STORAGE · .md", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        audit?.let { current ->
                            Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(12.dp)) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(current.target, style = MaterialTheme.typography.titleSmall)
                                    Text(current.reviewer, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    Text(str(if (reportError && audit != null && (screenState.answerDrafts.any { it.auditId == audit.id } ||
                            (screenState.incompatibleDraftCounts[audit.id] ?: 0) > 0))
                        R.string.export_note_with_drafts else if (reportError) R.string.export_note else R.string.file_warning))
                    AuditFailure(error)
                },
                confirmButton = {
                    Button(enabled = !archive.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), onClick = {
                        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearError)
                        archive.retryExport()
                    }) { Text(str(R.string.retry_save)) }
                },
                dismissButton = { TextButton(onClick = closeError, modifier = Modifier.fillMaxWidth()) { Text(str(R.string.cancel)) } },
            )
        } else {
            AlertDialog(
                onDismissRequest = closeError,
                text = { Text(str(error)) },
                confirmButton = {
                    TextButton(onClick = { archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearError) }) {
                        Text(str(R.string.close))
                    }
                },
            )
        }
    }
    if (screenState.recoveryNotice && screenState.error == null && !incompatibleTopic) {
        AlertDialog(
            onDismissRequest = { archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearRecoveryNotice) },
            text = { Text(str(R.string.recovery_notice)) },
            confirmButton = {
                TextButton(onClick = { archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearRecoveryNotice) }) {
                    Text(str(R.string.close))
                }
            },
        )
    }
    if (leavePrompt && audit != null && tree != null) {
        AuditPrompt(
            onDismissRequest = { leavePrompt = false },
            title = { DialogHeading(str(R.string.unsaved_answer_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(str(R.string.unsaved_answer_body))
                    if (screenState.draftWriteFailed) {
                        AuditFailure(R.string.draft_write_failed)
                        TextButton(onClick = {
                            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.RetryPendingDrafts)
                        }) { Text(str(R.string.retry)) }
                    }
                }
            },
            confirmButton = {
                Button(modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !archive.busy && !screenState.draftWriteFailed, onClick = {
                    leavePrompt = false
                    val nodeId = screenState.draftNodeId ?: audit.sessions[tree.id]?.path?.lastOrNull() ?: tree.startNode
                    archive.persistDraft(audit, tree.id, nodeId, draft, screenState.draftChoiceText)
                    performBack()
                }) { Text(str(R.string.keep_draft)) }
            },
            dismissButton = {
                Row {
                    TextButton(enabled = !archive.busy, onClick = { leavePrompt = false }) { Text(str(R.string.stay_here)) }
                    TextButton(enabled = !archive.busy, onClick = {
                        val nodeId = screenState.draftNodeId ?: audit.sessions[tree.id]?.path?.lastOrNull() ?: tree.startNode
                        archive.discardDraft(audit, tree.id, nodeId) {
                            leavePrompt = false
                            performBack()
                        }
                    }) { Text(str(R.string.discard_draft), color = MaterialTheme.colorScheme.error) }
                }
            },
        )
    }
}

@Composable
private fun ArchiveList(records: List<AuditRecord>, archive: ArchiveViewModel, listState: LazyListState, open: (String) -> Unit) {
    val state by archive.uiState.collectAsStateWithLifecycle()
    var closeDraftPrompt by rememberSaveable { mutableStateOf(false) }
    var discardingCreateDraft by rememberSaveable { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val targetFocus = remember { FocusRequester() }
    val reviewerFocus = remember { FocusRequester() }
    LaunchedEffect(state.createFormOpen, state.createFormRequested, state.createDraftId, state.createDrafts, discardingCreateDraft) {
        if (state.createFormOpen && !state.createFormRequested && state.createDraftId == null && !discardingCreateDraft) {
            val lastDraft = state.createDrafts.lastOrNull()
            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.OpenCreateDraft(lastDraft?.id))
        }
    }
    LaunchedEffect(state.createFormRequested) {
        if (state.createFormRequested) {
            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.OpenCreateDraft(null))
            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetCreateFormOpen(true))
            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ConsumeCreateFormRequest)
        }
    }
    LaunchedEffect(state.createCloseRequested) {
        if (state.createCloseRequested) {
            closeDraftPrompt = true
            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ConsumeCloseCreateFormRequest)
        }
    }
    LaunchedEffect(state.createDraftWritePending, state.createDraftWriteFailed, discardingCreateDraft) {
        if (discardingCreateDraft && !state.createDraftWritePending && !state.createDraftWriteFailed) {
            discardingCreateDraft = false
            closeDraftPrompt = false
            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetCreateFormOpen(false))
            submitted = false
        }
    }
    BackHandler(enabled = state.createFormOpen && !archive.busy, onBack = { closeDraftPrompt = true })
    if (state.createFormOpen) {
        Column(Modifier.fillMaxSize().padding(top = 12.dp)) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (!state.createDraftWriteFailed) {
                    AuditHint("MASVS-STORAGE", str(R.string.new_audit_help), Icons.Outlined.Layers)
                } else {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(str(R.string.create_draft_write_failed), Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
                            TextButton(onClick = { archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.RetryCreateDraft) }) {
                                Text(str(R.string.retry))
                            }
                        }
                    }
                }
                OutlinedTextField(state.createTarget, {
                    state.createDraftId?.let { id -> archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.CreateDraftChanged(id, it.take(150), state.createReviewer)) }
                }, modifier = Modifier.fillMaxWidth().focusRequester(targetFocus), enabled = !archive.busy, singleLine = true, isError = submitted && state.createTarget.isBlank(),
                    label = { Text(str(R.string.target)) }, placeholder = { Text(str(R.string.target_example)) }, supportingText = {
                        if (submitted && state.createTarget.isBlank()) Text(str(R.string.required_field),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                    })
                OutlinedTextField(state.createReviewer, {
                    state.createDraftId?.let { id -> archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.CreateDraftChanged(id, state.createTarget, it.take(80))) }
                }, modifier = Modifier.fillMaxWidth().focusRequester(reviewerFocus), enabled = !archive.busy, singleLine = true, isError = submitted && state.createReviewer.isBlank(),
                    label = { Text(str(R.string.reviewer)) }, placeholder = { Text(str(R.string.reviewer_example)) }, supportingText = {
                        if (submitted && state.createReviewer.isBlank()) Text(str(R.string.required_field),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                    })
                if (state.error == R.string.save_error) AuditFailure(R.string.save_error) {
                    archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearError)
                }
                Text(str(R.string.demo), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                if (!state.createDraftWriteFailed && (state.createDraftWritePending || state.createDraftId?.let { id -> state.createDrafts.any { it.id == id } } == true)) {
                    Text(
                        str(if (state.createDraftWritePending) R.string.saving_draft else R.string.draft_saved),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            Button(enabled = !archive.busy && !state.createDraftWritePending,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                onClick = {
                    if (state.createDraftWriteFailed) {
                        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.RetryCreateDraft)
                    } else {
                    submitted = true
                    if (state.createTarget.isNotBlank() && state.createReviewer.isNotBlank()) {
                        archive.create(state.createTarget, state.createReviewer) {
                            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetCreateFormOpen(false))
                            submitted = false
                            open(it)
                        }
                    } else if (state.createTarget.isBlank()) targetFocus.requestFocus() else reviewerFocus.requestFocus()
                    }
                }) {
                Icon(Icons.Outlined.ArrowForward, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(str(when {
                    state.createDraftWriteFailed -> R.string.retry
                    state.error == R.string.save_error -> R.string.retry_save
                    else -> R.string.begin
                }))
            }
        }
    } else {
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
        ) {
            if (records.isNotEmpty()) item {
                Text(str(R.string.records), style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() })
            }
            if (records.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                            }
                        }
                        Text(str(R.string.empty_archive_title), style = MaterialTheme.typography.titleLarge,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.semantics { heading() })
                        Text(str(R.string.empty_archive_body), color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
            items(records, key = { it.id }) { record ->
                val parts = record.target.split(" · ")
                val displayName = parts.firstOrNull().orEmpty()
                OutlinedCard(enabled = !archive.busy, onClick = { open(record.id) }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(displayName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (parts.size > 1) Text(parts.drop(1).joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (state.answerDrafts.any { it.auditId == record.id } || (state.incompatibleDraftCounts[record.id] ?: 0) > 0) {
                                Text(str(R.string.audit_drafts) + " · ", color = MaterialTheme.colorScheme.primary)
                            }
                            Text(str(R.string.record_metadata, record.reviewer, DateFormat.getDateInstance(DateFormat.MEDIUM, LocalConfiguration.current.locales[0]).format(Date(record.createdAt))),
                                modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${record.summary().resolved} / 6", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            if (state.createDrafts.isNotEmpty()) {
                item { Text(str(R.string.saved_create_drafts), style = MaterialTheme.typography.titleMedium) }
                items(state.createDrafts, key = { "create-draft-${it.id}" }) { draft ->
                    OutlinedCard(enabled = !archive.busy, onClick = {
                        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.OpenCreateDraft(draft.id)); archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetCreateFormOpen(true))
                    }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(draft.target.ifBlank { str(R.string.new_audit) }, style = MaterialTheme.typography.titleSmall)
                            Text(draft.reviewer.ifBlank { str(R.string.reviewer) }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = {
                                archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.OpenCreateDraft(draft.id)); archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetCreateFormOpen(true))
                            }) { Text(str(R.string.resume_draft)) }
                        }
                    }
                }
            }
            item {
                AuditHint(str(R.string.local), str(R.string.archive_note), Icons.Outlined.Info)
            }
            item { Text(str(R.string.demo), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        }
        Button(enabled = !archive.busy, onClick = {
            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.OpenCreateDraft(null))
            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetCreateFormOpen(true))
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(str(R.string.new_audit)) }
    }
    }
    if (closeDraftPrompt) {
        AuditPrompt(
            onDismissRequest = { closeDraftPrompt = false },
            title = { DialogHeading(str(R.string.save_create_draft_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(str(R.string.save_create_draft_body))
                    if (state.createDraftWritePending) Text(str(R.string.saving_draft), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (state.createDraftWriteFailed) {
                        AuditFailure(R.string.create_draft_write_failed)
                        TextButton(onClick = { archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.RetryCreateDraft) }) {
                            Text(str(R.string.retry))
                        }
                    }
                }
            },
            confirmButton = {
                Button(modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !state.createDraftWritePending && !state.createDraftWriteFailed,
                    onClick = { closeDraftPrompt = false; archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetCreateFormOpen(false)) }) {
                    Text(str(R.string.keep_draft))
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { closeDraftPrompt = false }) { Text(str(R.string.cancel)) }
                    TextButton(onClick = {
                        discardingCreateDraft = true
                        state.createDraftId?.let { id -> archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearCreateDraft(id)) }
                            ?: run { archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetCreateFormOpen(false)); closeDraftPrompt = false; discardingCreateDraft = false }
                    }) { Text(str(R.string.discard_draft), color = MaterialTheme.colorScheme.error) }
                }
            },
        )
    }
}

@Composable
private fun Dashboard(
    audit: AuditRecord,
    archive: ArchiveViewModel,
    listState: LazyListState,
    back: () -> Unit,
    palette: AuditPalette,
    catalogSampleRequested: Boolean,
    onCatalogSampleRequestHandled: () -> Unit,
    editDetailsRequested: Boolean,
    onEditDetailsRequestHandled: () -> Unit,
    recordDetailsRequested: Boolean,
    onRecordDetailsRequestHandled: () -> Unit,
    select: (String) -> Unit,
    selectCategory: (String) -> Unit,
    openSearch: () -> Unit,
) {
    val archiveState by archive.uiState.collectAsStateWithLifecycle()
    val searchTopicsDescription = str(R.string.search_topics)
    val closeDescription = str(R.string.close)
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var export by rememberSaveable { mutableStateOf(false) }
    var editingDetails by rememberSaveable(audit.id) { mutableStateOf(false) }
    var showRecordDetails by rememberSaveable(audit.id) { mutableStateOf(false) }
    var editTarget by rememberSaveable(audit.id) { mutableStateOf(audit.target) }
    var editReviewer by rememberSaveable(audit.id) { mutableStateOf(audit.reviewer) }
    var detailsSubmitted by rememberSaveable(audit.id) { mutableStateOf(false) }
    var closeEditPrompt by rememberSaveable(audit.id) { mutableStateOf(false) }
    var showScaleSample by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(catalogSampleRequested) {
        if (catalogSampleRequested) {
            showScaleSample = true
            onCatalogSampleRequestHandled()
        }
    }
    LaunchedEffect(editDetailsRequested) {
        if (editDetailsRequested) {
            editTarget = audit.target
            editReviewer = audit.reviewer
            detailsSubmitted = false
            editingDetails = true
            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetEditDetailsOpen(true))
            onEditDetailsRequestHandled()
        }
    }
    LaunchedEffect(archiveState.editDetailsCloseRequested) {
        if (archiveState.editDetailsCloseRequested) {
            if (editTarget != audit.target || editReviewer != audit.reviewer) {
                closeEditPrompt = true
            } else {
                editingDetails = false
                archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetEditDetailsOpen(false))
            }
            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ConsumeCloseEditDetailsRequest)
        }
    }
    LaunchedEffect(recordDetailsRequested) {
        if (recordDetailsRequested) {
            showRecordDetails = true
            onRecordDetailsRequestHandled()
        }
    }
    val picker = rememberLauncherForActivityResult(CreateDocument("text/markdown")) { archive.export(it, true) }
    val impactCounts = if (export || confirmDelete) {
        val entries = audit.sessions.values.flatMap { it.annotations.values }
        str(R.string.audit_impact,
            audit.sessions.values.sumOf { (it.path.size - 1).coerceAtLeast(0) },
            entries.count { it.attachment.isNotBlank() }, archiveState.answerDrafts.count { it.auditId == audit.id } +
                (archiveState.incompatibleDraftCounts[audit.id] ?: 0))
    } else null
    if (export) Confirm(
        R.string.export,
        if (archiveState.answerDrafts.any { it.auditId == audit.id } || (archiveState.incompatibleDraftCounts[audit.id] ?: 0) > 0)
            R.string.export_note_with_drafts else R.string.export_note,
        { export = false }, contextLabel = impactCounts?.let { audit.target + " · " + audit.reviewer + "\n" + it },
    ) {
        archive.prepareReport(audit)
        picker.launch("MASVS-${audit.id}.md")
    }
    if (confirmDelete) Confirm(R.string.delete_audit, R.string.delete_prompt, { confirmDelete = false }, destructive = true,
        explanationArgs = listOf(audit.target), contextLabel = impactCounts,
        subject = {
            Text(audit.target, style = MaterialTheme.typography.titleMedium)
            val date = DateFormat.getDateInstance(DateFormat.MEDIUM, LocalConfiguration.current.locales[0]).format(Date(audit.createdAt))
            Text(str(R.string.record_metadata, audit.reviewer, date), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }) {
        archive.delete(audit.id) { back() }
    }
    if (showRecordDetails) {
        Dialog(
            onDismissRequest = { showRecordDetails = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 500.dp).fillMaxWidth().heightIn(max = 640.dp).padding(horizontal = 20.dp, vertical = 12.dp),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
            ) {
                Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                            Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(12.dp).size(28.dp))
                        }
                        Text(str(R.string.record_details), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                        IconButton(onClick = { showRecordDetails = false }, modifier = Modifier.semantics {
                            contentDescription = closeDescription
                        }) { Text("×", style = MaterialTheme.typography.headlineMedium) }
                    }
                    Column(
                        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(str(R.string.target), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(audit.target, style = MaterialTheme.typography.bodyLarge)
                        Text(str(R.string.reviewer), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(audit.reviewer, style = MaterialTheme.typography.bodyLarge)
                        Text(str(R.string.created), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(auditRecordDateTime(audit.createdAt, LocalConfiguration.current.locales[0]), style = MaterialTheme.typography.bodyLarge)
                        Text(str(R.string.record_id), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SelectionContainer { Text(audit.id, style = MaterialTheme.typography.bodyMedium) }
                    }
                    OutlinedButton(
                        enabled = !archive.busy,
                        onClick = {
                            showRecordDetails = false
                            editTarget = audit.target
                            editReviewer = audit.reviewer
                            detailsSubmitted = false
                            editingDetails = true
                            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetEditDetailsOpen(true))
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(str(R.string.edit_details))
                    }
                    TextButton(
                        enabled = !archive.busy,
                        onClick = { showRecordDetails = false; confirmDelete = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(8.dp))
                        Text(str(R.string.delete_audit), color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { showRecordDetails = false }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(str(R.string.close))
                    }
                }
            }
        }
    }
    if (closeEditPrompt) {
        AuditPrompt(
            onDismissRequest = { closeEditPrompt = false },
            title = { DialogHeading(str(R.string.discard_changes)) },
            text = { Text(str(R.string.discard_audit_details_prompt)) },
            confirmButton = {
                TextButton(enabled = !archive.busy, onClick = {
                    closeEditPrompt = false
                    editingDetails = false
                    detailsSubmitted = false
                    archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetEditDetailsOpen(false))
                }) { Text(str(R.string.discard_changes), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { closeEditPrompt = false }) { Text(str(R.string.keep_editing)) } },
        )
    }
    val trees = StorageAuditorTrees.allStorageTrees
    val context = LocalContext.current
    val categories = auditorCategoriesInDesignOrder()
    val (resolved, counts) = remember(audit) { audit.summary() }
    val answerDrafts = archiveState.answerDrafts.filter { it.auditId == audit.id }
    val nextTree = answerDrafts.firstOrNull()?.let { StorageAuditorTrees.getTree(it.treeId) }
        ?: trees.firstOrNull { it.status(audit.sessions[it.id]) == "partial" }
        ?: trees.firstOrNull { it.status(audit.sessions[it.id]) == "pending" }
        ?: trees.firstOrNull { it.needsEvidence(audit) }
    val panelText = if (palette.panel.luminance() < 0.35f) Color.White else Color(0xFF18262C)
    Column(Modifier.fillMaxSize()) {
    if (editingDetails) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            OutlinedTextField(
                value = editTarget,
                onValueChange = { editTarget = it.take(150) },
                enabled = !archive.busy,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = detailsSubmitted && editTarget.isBlank(),
                label = { Text(str(R.string.target)) },
                supportingText = { if (detailsSubmitted && editTarget.isBlank()) Text(str(R.string.required_field)) },
            )
            OutlinedTextField(
                value = editReviewer,
                onValueChange = { editReviewer = it.take(80) },
                enabled = !archive.busy,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = detailsSubmitted && editReviewer.isBlank(),
                label = { Text(str(R.string.reviewer)) },
                supportingText = { if (detailsSubmitted && editReviewer.isBlank()) Text(str(R.string.required_field)) },
            )
            Text(str(R.string.demo), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Button(
            enabled = !archive.busy,
            onClick = {
                detailsSubmitted = true
                if (editTarget.isNotBlank() && editReviewer.isNotBlank()) {
                    archive.updateDetails(audit, editTarget, editReviewer) {
                        editingDetails = false
                        detailsSubmitted = false
                        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetEditDetailsOpen(false))
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) { Text(str(R.string.save_changes)) }
    } else {
    LazyColumn(state = listState, modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(top = 14.dp, bottom = 20.dp)) {
        item {
            ElevatedCard(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.elevatedCardColors(containerColor = palette.panel, contentColor = panelText),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Outlined.Layers, null, Modifier.size(15.dp), tint = palette.accent)
                                Text(str(R.string.audit_storage).uppercase(LocalConfiguration.current.locales[0]), color = palette.accent,
                                    style = MaterialTheme.typography.labelSmall)
                            }
                            val targetParts = audit.target.split(" · ")
                            Text(
                                targetParts.firstOrNull().orEmpty(),
                                style = MaterialTheme.typography.headlineSmall.copy(lineBreak = LineBreak.Heading),
                                color = panelText,
                            )
                            if (targetParts.size > 1) {
                                Text(targetParts.drop(1).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = panelText)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Outlined.PersonOutline, null, Modifier.size(15.dp), tint = panelText)
                                Text(audit.reviewer, style = MaterialTheme.typography.bodySmall, color = panelText)
                            }
                        }
                        ProgressGauge(resolved, trees.size, palette.accent, panelText)
                    }
                    HorizontalDivider(color = panelText.copy(alpha = 0.22f))
                    Text(str(R.string.audit_metrics), color = panelText, style = MaterialTheme.typography.labelMedium)
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val compact = maxWidth < 300.dp || LocalConfiguration.current.fontScale > 1.1f
                        val rows = if (compact) listOf(listOf("pass", "fail"), listOf("warning", "info"))
                            else listOf(listOf("pass", "fail", "warning", "info"))
                        Column(verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 0.dp)) {
                            rows.forEach { row ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    row.forEach { key ->
                                        DashboardCounter(key, counts[key] ?: 0, panelText, Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (nextTree != null) {
            item {
                Button(enabled = !archive.busy, onClick = { select(nextTree.id) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(50)) {
                    Icon(Icons.Outlined.ArrowForward, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    val action = when {
                        answerDrafts.isNotEmpty() -> R.string.audit_resumedraft
                        nextTree.status(audit.sessions[nextTree.id]) == "partial" -> R.string.audit_continuework
                        nextTree.needsEvidence(audit) -> R.string.audit_resumewarning
                        else -> R.string.audit_starttopic
                    }
                    Text(str(action) + " · " + nextTree.id.uppercase())
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(str(R.string.domains), style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() })
                    Text(str(R.string.catalog_counts, categories.size,
                        categories.sumOf { it.items.size }),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(
                    enabled = !archive.busy,
                    onClick = openSearch,
                    modifier = Modifier.semantics { contentDescription = searchTopicsDescription },
                ) { SearchGlyph(); Spacer(Modifier.width(8.dp)); Text(str(R.string.audit_search)) }
            }
        }
        if (answerDrafts.isNotEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(str(R.string.saved_drafts), style = MaterialTheme.typography.titleSmall)
                        answerDrafts.forEach { savedDraft ->
                            val savedTree = StorageAuditorTrees.getTree(savedDraft.treeId)
                            if (savedTree != null) {
                                TextButton(enabled = !archive.busy, onClick = { select(savedTree.id) }) {
                                    Text("${savedTree.id.uppercase()} · ${str(labelId(savedTree.title))} · ${str(R.string.resume_draft)}")
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "domain-list") {
            categories.groupBy { it.titleRes == CommonR.string.masvs_storage }.forEach { (active, group) ->
                if (!active) {
                    Text(str(R.string.audit_planned), Modifier.padding(top = 20.dp), style = MaterialTheme.typography.titleSmall)
                    Text(str(R.string.audit_catalog), Modifier.padding(top = 4.dp, bottom = 10.dp),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column {
                    group.forEachIndexed { index, category ->
                        if (index > 0) HorizontalDivider()
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(
                                enabled = !archive.busy,
                                role = Role.Button,
                                onClickLabel = str(R.string.open_domain),
                            ) {
                                selectCategory(context.resources.getResourceEntryName(category.titleRes))
                            }.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DomainIcon(category.titleRes)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(str(categoryNameRes(category.titleRes)), style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(str(category.titleRes), style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (active) Text(str(R.string.audit_active), style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Text(str(R.string.domain_topic_count, category.items.size), style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            DecorativeChevron()
                        }
                    }
                }
            }
            }
        }
        item {
            TextButton(enabled = !archive.busy, onClick = { confirmDelete = true }) {
                Text(str(R.string.delete_audit), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    HorizontalDivider()
    val footer = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp).heightIn(min = 52.dp)
    val exportLabel: @Composable RowScope.() -> Unit = {
        Icon(Icons.Outlined.FileDownload, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(str(R.string.export))
    }
    if (nextTree == null) Button({ export = true }, footer, enabled = !archive.busy, content = exportLabel)
    else OutlinedButton({ export = true }, footer, enabled = !archive.busy, content = exportLabel)
    }
    }
    if (showScaleSample) ScaleSampleDialog(audit.target.substringBefore(" · "), palette) { showScaleSample = false }
}

@Composable
private fun SearchTopics(
    audit: AuditRecord,
    archive: ArchiveViewModel,
    listState: LazyListState,
    select: (String) -> Unit,
) {
    val archiveState by archive.uiState.collectAsStateWithLifecycle()
    val query = archiveState.dashboardQuery
    val filter = archiveState.dashboardTopicFilter
    val context = LocalContext.current
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var plannedTopic by remember { mutableStateOf<Pair<Int, MasweItemData>?>(null) }
    val normalizedQuery = query.trim().lowercase()
    val answerDrafts = archiveState.answerDrafts.filter { it.auditId == audit.id }
    val visibleItems = auditorCategoriesInDesignOrder().flatMap { category ->
        category.items.map { category to it }
    }.filter { (category, item) ->
        normalizedQuery.isEmpty() || item.meta.masweId.lowercase().contains(normalizedQuery) ||
        context.getString(topicTitleRes(item)).lowercase().contains(normalizedQuery) ||
            context.getString(catalogTopicTitleRes(item)).lowercase().contains(normalizedQuery) ||
            context.getString(item.meta.titleRes).lowercase().contains(normalizedQuery) ||
            context.getString(categoryNameRes(category.titleRes)).lowercase().contains(normalizedQuery) ||
            context.getString(category.titleRes).lowercase().contains(normalizedQuery)
    }.filter { (_, item) ->
        val tree = StorageAuditorTrees.getTree(item.meta.masweId)
        val status = tree?.status(audit.sessions[tree.id])
        when (filter) {
            "active" -> tree != null
            "drafts" -> tree != null && answerDrafts.any { it.treeId == tree.id }
            "missing" -> tree?.needsEvidence(audit) == true
            "open" -> tree != null && (status in setOf("pending", "partial", "warning") || tree.needsEvidence(audit))
            "findings" -> status == "fail"
            "pass", "partial", "pending", "info" -> status == filter
            else -> true
        }
    }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(0.dp),
            contentPadding = PaddingValues(bottom = 20.dp),
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetDashboardQuery(it.take(100))) },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    singleLine = true,
                    label = { Text(str(R.string.search_topics)) },
                    placeholder = { Text(str(R.string.search_topics_hint)) },
                    trailingIcon = if (query.isNotEmpty()) ({
                        TextButton(onClick = { archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetDashboardQuery("")) }) {
                            Text(str(R.string.clear))
                        }
                    }) else null,
                )
            }
            item {
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    FilterChip(filter == "active", {
                        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetDashboardTopicFilter(if (filter == "active") "all" else "active"))
                    }, enabled = !archive.busy, label = { Text(str(R.string.audit_only_active)) })
                    TextButton(onClick = { showFilters = true }, enabled = !archive.busy) {
                        Icon(Icons.Outlined.FilterList, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str(if (filter in listOf("all", "active")) R.string.filter_topics else topicFilters.firstOrNull { it.first == filter }?.second ?: R.string.filter_topics))
                    }
                }
            }
            item {
                Text(str(R.string.search_results_count, visibleItems.size),
                    modifier = Modifier.padding(bottom = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (visibleItems.isEmpty()) {
                item {
                    OutlinedCard(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
                        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Surface(Modifier.size(72.dp), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                Box(contentAlignment = Alignment.Center) { SearchGlyph() }
                            }
                            Text(str(R.string.no_topics_found), modifier = Modifier.semantics { heading() })
                            TextButton(onClick = {
                                archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetDashboardQuery(""))
                                archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetDashboardTopicFilter("all"))
                            }) { Text(str(R.string.clear_filter)) }
                        }
                    }
                }
            }
            itemsIndexed(visibleItems, key = { _, value -> "search-${value.second.meta.masweId}" }) { index, (category, item) ->
                val tree = StorageAuditorTrees.getTree(item.meta.masweId)
                val status = tree?.status(audit.sessions[tree.id])
                val categoryLabel = str(categoryNameRes(category.titleRes))
                Surface(
                    onClick = { if (tree == null) plannedTopic = category.titleRes to item else select(tree.id) },
                    enabled = !archive.busy, modifier = Modifier.fillMaxWidth().semantics { stateDescription = categoryLabel },
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(
                        topStart = if (index == 0) 18.dp else 0.dp, topEnd = if (index == 0) 18.dp else 0.dp,
                        bottomStart = if (index == visibleItems.lastIndex) 18.dp else 0.dp,
                        bottomEnd = if (index == visibleItems.lastIndex) 18.dp else 0.dp),
                ) {
                    Column {
                        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(str(topicTitleRes(item)), style = MaterialTheme.typography.titleSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(item.meta.masweId, style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    StatusBadge(status ?: "planned", inline = true)
                                }
                                if (tree != null && answerDrafts.any { it.treeId == tree.id }) {
                                    Text(str(R.string.draft_saved), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            DecorativeChevron()
                        }
                        if (index < visibleItems.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 14.dp))
                    }
                }
            }
        }
    }
    plannedTopic?.let { (categoryTitle, item) ->
        PlannedTopicScreen(item, categoryTitle, onClose = { plannedTopic = null })
    }
    if (showFilters) TopicFilters(filter, onDismiss = { showFilters = false }) { selected ->
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetDashboardTopicFilter(selected))
        showFilters = false
    }
}

private val topicFilters = listOf("all" to R.string.scale_all, "open" to R.string.filter_open,
    "findings" to R.string.filter_findings, "active" to R.string.audit_only_active,
    "drafts" to R.string.audit_drafts, "missing" to R.string.audit_missing,
    "pass" to R.string.pass, "info" to R.string.info, "partial" to R.string.partial,
    "pending" to R.string.pending)

@Composable
private fun CategoryTopics(
    audit: AuditRecord,
    category: com.hasantuncay.mobsec.common.models.MasvsCategoryData,
    archive: ArchiveViewModel,
    listState: LazyListState,
    select: (String) -> Unit,
) {
    val archiveState by archive.uiState.collectAsStateWithLifecycle()
    val filter = archiveState.categoryTopicFilter
    var plannedTopic by remember { mutableStateOf<MasweItemData?>(null) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val answerDrafts = archiveState.answerDrafts.filter { it.auditId == audit.id }
    val visibleItems = category.items.filter { item ->
        val tree = StorageAuditorTrees.getTree(item.meta.masweId)
        val status = tree?.status(audit.sessions[tree.id])
        when (filter) {
            "active" -> tree != null
            "drafts" -> tree != null && answerDrafts.any { it.treeId == tree.id }
            "missing" -> tree?.needsEvidence(audit) == true
            "open" -> tree != null && (status in setOf("pending", "partial", "warning") || tree.needsEvidence(audit))
            "findings" -> status == "fail"
            "pass", "partial", "pending", "info" -> status == filter
            else -> true
        }
    }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 20.dp),
        ) {
            item {
                val categoryCode = LocalContext.current.resources.getResourceEntryName(category.titleRes)
                    .uppercase().replace('_', '-')
                val categoryLabel = str(R.string.category_topic_header, categoryCode, category.items.size)
                val progressDescription = str(R.string.category_progress,
                    category.items.count { item ->
                        val tree = StorageAuditorTrees.getTree(item.meta.masweId) ?: return@count false
                        tree.status(audit.sessions[tree.id]) in setOf("pass", "fail", "info")
                    }, category.items.size,
                    category.items.count { StorageAuditorTrees.getTree(it.meta.masweId) != null })
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(categoryLabel,
                        modifier = Modifier.weight(1f).semantics { contentDescription = "$categoryLabel · $progressDescription" },
                        style = MaterialTheme.typography.labelMedium)
                    TextButton(onClick = { showFilters = true }, enabled = !archive.busy) {
                        Icon(Icons.Outlined.FilterList, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str(topicFilters.firstOrNull { it.first == filter }?.second ?: R.string.scale_all))
                    }
                }
            }
            if (filter != "all") item {
                Text(str(R.string.search_results_count, visibleItems.size),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (visibleItems.isEmpty()) {
                item {
                    OutlinedCard(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 280.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Box(
                                Modifier.size(72.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Surface(
                                    Modifier.fillMaxSize(),
                                    shape = RoundedCornerShape(22.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {}
                                SearchGlyph()
                            }
                            Text(
                                str(R.string.no_topics_found),
                                modifier = Modifier.semantics { heading() },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            TextButton(onClick = {
                                archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetCategoryTopicFilter("all"))
                            }) { Text(str(R.string.clear_filter)) }
                        }
                    }
                }
            }
            if (visibleItems.isNotEmpty()) {
                item {
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column {
                            visibleItems.forEachIndexed { index, item ->
                                val tree = StorageAuditorTrees.getTree(item.meta.masweId)
                                val status = tree?.status(audit.sessions[tree.id])
                                if (index > 0) HorizontalDivider()
                                Row(
                                    Modifier.fillMaxWidth().heightIn(min = 68.dp).clickable(
                                        enabled = !archive.busy,
                                        role = Role.Button,
                                        onClickLabel = str(R.string.open_topic),
                                    ) {
                                        if (tree == null) plannedTopic = item else select(tree.id)
                                    }.padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(str(topicTitleRes(item)), style = MaterialTheme.typography.titleSmall)
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(item.meta.masweId, style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            StatusBadge(status ?: "planned", inline = true)
                                        }
                                        if (tree != null && answerDrafts.any { it.treeId == tree.id }) {
                                            Text(str(R.string.draft_saved), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    DecorativeChevron()
                                }
                            }
                        }
                }
            }
        }
    }
    }
    plannedTopic?.let { item ->
        PlannedTopicScreen(item, category.titleRes, onClose = { plannedTopic = null })
    }
    if (showFilters) TopicFilters(filter, onDismiss = { showFilters = false }) { selected ->
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetCategoryTopicFilter(selected))
        showFilters = false
    }
}

@Composable
private fun TopicFilters(filter: String, onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    AuditPrompt(
        onDismissRequest = onDismiss,
        title = { DialogHeading(str(R.string.filter_topics)) },
        icon = Icons.Outlined.FilterList,
        text = {
            topicFilters.forEach { (key, label) ->
                Surface(selected = filter == key, onClick = {
                    onSelect(key)
                }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
                    color = if (filter == key) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(str(label), Modifier.weight(1f))
                        if (filter == key) Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text(str(R.string.cancel)) } },
    )
}

@Composable
private fun PlannedTopicScreen(
    item: MasweItemData,
    categoryTitleRes: Int,
    onClose: () -> Unit,
) {
    val backLabel = str(R.string.back)
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose, modifier = Modifier.semantics {
                        contentDescription = backLabel
                    }) { BackGlyph() }
                    Text(
                        str(R.string.planned_topic_status),
                        Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                Text(item.meta.masweId, style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(str(topicTitleRes(item)), style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() })
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(topStart = 0.dp, bottomStart = 0.dp, topEnd = 16.dp, bottomEnd = 16.dp),
                ) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(str(categoryTitleRes), style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary)
                        Text(str(R.string.planned_topic_note), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(str(R.string.back))
                }
            }
        }
    }
}

@Composable
private fun DecorativeChevron() {
    Text(
        "›",
        modifier = Modifier.clearAndSetSemantics { },
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun SearchGlyph() {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(20.dp).clearAndSetSemantics { }) {
        val radius = size.minDimension * 0.28f
        val center = Offset(size.width * 0.42f, size.height * 0.42f)
        drawCircle(color, radius, center, style = Stroke(width = 2.dp.toPx()))
        drawLine(
            color,
            Offset(center.x + radius * 0.68f, center.y + radius * 0.68f),
            Offset(size.width * 0.88f, size.height * 0.88f),
            strokeWidth = 2.dp.toPx(),
        )
    }
}

@Composable
private fun BackGlyph(color: Color = MaterialTheme.colorScheme.onSurface) {
    Canvas(Modifier.size(24.dp).clearAndSetSemantics { }) {
        val strokeWidth = 2.dp.toPx()
        val centerY = size.height / 2f
        val tipX = size.width * 0.25f
        val tipY = centerY
        drawLine(color, Offset(tipX, tipY), Offset(size.width * 0.76f, centerY), strokeWidth)
        drawLine(color, Offset(tipX, tipY), Offset(size.width * 0.48f, size.height * 0.22f), strokeWidth)
        drawLine(color, Offset(tipX, tipY), Offset(size.width * 0.48f, size.height * 0.78f), strokeWidth)
    }
}

private val topicTitleResources = listOf(
        R.string.topic_0001_title,
        R.string.topic_0002_title,
        R.string.topic_0003_title,
        R.string.topic_0004_title,
        R.string.topic_0005_title,
        R.string.topic_0006_title,
        R.string.topic_0007_title,
        R.string.topic_0008_title,
        R.string.topic_0009_title,
        R.string.topic_0010_title,
        R.string.topic_0011_title,
        R.string.topic_0012_title,
        R.string.topic_0013_title,
        R.string.topic_0014_title,
        R.string.topic_0015_title,
        R.string.topic_0016_title,
        R.string.topic_0017_title,
        R.string.topic_0018_title,
        R.string.topic_0019_title,
        R.string.topic_0020_title,
        R.string.topic_0021_title,
        R.string.topic_0022_title,
        R.string.topic_0023_title,
        R.string.topic_0024_title,
        R.string.topic_0025_title,
        R.string.topic_0026_title,
        R.string.topic_0027_title,
        R.string.topic_0028_title,
        R.string.topic_0029_title,
        R.string.topic_0030_title,
        R.string.topic_0031_title,
        R.string.topic_0032_title,
        R.string.topic_0033_title,
        R.string.topic_0034_title,
        R.string.topic_0035_title,
        R.string.topic_0036_title,
        R.string.topic_0037_title,
        R.string.topic_0038_title,
        R.string.topic_0039_title,
        R.string.topic_0040_title,
        R.string.topic_0041_title,
        R.string.topic_0042_title,
        R.string.topic_0043_title,
        R.string.topic_0044_title,
        R.string.topic_0045_title,
        R.string.topic_0046_title,
        R.string.topic_0047_title,
        R.string.topic_0048_title,
        R.string.topic_0049_title,
        R.string.topic_0050_title,
        R.string.topic_0051_title,
        R.string.topic_0052_title,
        R.string.topic_0053_title,
        R.string.topic_0054_title,
        R.string.topic_0055_title,
        R.string.topic_0056_title,
        R.string.topic_0057_title,
        R.string.topic_0058_title,
        R.string.topic_0059_title,
        R.string.topic_0060_title,
        R.string.topic_0061_title,
        R.string.topic_0062_title,
        R.string.topic_0063_title,
        R.string.topic_0064_title,
        R.string.topic_0065_title,
        R.string.topic_0066_title,
        R.string.topic_0067_title,
        R.string.topic_0068_title,
        R.string.topic_0069_title,
        R.string.topic_0070_title,
        R.string.topic_0071_title,
        R.string.topic_0072_title,
        R.string.topic_0073_title,
        R.string.topic_0074_title,
        R.string.topic_0075_title,
        R.string.topic_0076_title,
        R.string.topic_0077_title,
        R.string.topic_0078_title
)

private fun topicTitleRes(item: MasweItemData): Int =
    StorageAuditorTrees.getTree(item.meta.masweId)?.let { labelId(it.title) } ?: catalogTopicTitleRes(item)

private fun catalogTopicTitleRes(item: MasweItemData): Int {
    val number = item.meta.masweId.substringAfterLast('-').toIntOrNull() ?: return item.meta.titleRes
    return topicTitleResources.getOrNull(number - 1) ?: item.meta.titleRes
}

private fun categoryNameRes(titleRes: Int): Int = when (titleRes) {
    CommonR.string.masvs_storage -> R.string.domain_storage
    CommonR.string.masvs_crypto -> R.string.domain_crypto
    CommonR.string.masvs_network -> R.string.domain_network
    CommonR.string.masvs_auth -> R.string.domain_auth
    CommonR.string.masvs_platform -> R.string.domain_platform
    CommonR.string.masvs_code -> R.string.domain_code
    CommonR.string.masvs_resilience -> R.string.domain_resilience
    CommonR.string.masvs_privacy -> R.string.domain_privacy
    else -> titleRes
}

private fun auditorCategoriesInDesignOrder() = DashboardRegistry.categories.sortedBy { category ->
    when (category.titleRes) {
        CommonR.string.masvs_storage -> 0
        CommonR.string.masvs_crypto -> 1
        CommonR.string.masvs_auth -> 2
        CommonR.string.masvs_network -> 3
        CommonR.string.masvs_platform -> 4
        CommonR.string.masvs_code -> 5
        CommonR.string.masvs_resilience -> 6
        CommonR.string.masvs_privacy -> 7
        else -> Int.MAX_VALUE
    }
}

@Composable
private fun DomainIcon(titleRes: Int, sample: Boolean = false) {
    val iconRes = when (titleRes) {
        CommonR.string.masvs_storage -> R.drawable.ic_domain_storage
        CommonR.string.masvs_crypto -> R.drawable.ic_domain_crypto
        CommonR.string.masvs_auth -> R.drawable.ic_domain_auth
        CommonR.string.masvs_network -> R.drawable.ic_domain_network
        CommonR.string.masvs_platform -> R.drawable.ic_domain_platform
        CommonR.string.masvs_code -> R.drawable.ic_domain_code
        CommonR.string.masvs_resilience -> R.drawable.ic_domain_resilience
        CommonR.string.masvs_privacy -> R.drawable.ic_domain_privacy
        else -> R.drawable.ic_audit_brand
    }
    val active = titleRes == CommonR.string.masvs_storage
    Surface(modifier = Modifier.size(40.dp), shape = RoundedCornerShape(12.dp),
        color = if (sample) MaterialTheme.colorScheme.primaryContainer else if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(22.dp),
                tint = if (sample) MaterialTheme.colorScheme.primary else if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}


@Composable
private fun DashboardCounter(key: String, count: Int, panelText: Color, modifier: Modifier = Modifier) {
    val accessibleCount = str(R.string.count_label, str(labelId(key)), count)
    val (icon, stateColor) = when (key) {
        "pass" -> Icons.Outlined.CheckCircle to Color(0xFF62DEC0)
        "fail" -> Icons.Outlined.ErrorOutline to Color(0xFFFF7E85)
        "warning" -> Icons.Outlined.WarningAmber to Color(0xFFFFC45D)
        else -> Icons.Outlined.RemoveCircleOutline to Color(0xFFB8CBD8)
    }
    Column(modifier.semantics { contentDescription = accessibleCount },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, contentDescription = null, tint = stateColor, modifier = Modifier.size(18.dp))
            Text("$count", color = panelText, style = MaterialTheme.typography.titleMedium)
        }
        Text(
            str(labelId(key)),
            color = panelText,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp),
            maxLines = 1,
        )
    }
}

@Composable
private fun ProgressGauge(resolved: Int, total: Int, accent: Color, textColor: Color) {
    val progressDescription = str(R.string.progress_accessibility, resolved, total)
    Box(
        Modifier.size(96.dp).clearAndSetSemantics {
            contentDescription = progressDescription
            progressBarRangeInfo = ProgressBarRangeInfo(
                current = resolved.toFloat(),
                range = 0f..total.coerceAtLeast(1).toFloat(),
            )
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            if (total > 12) {
                drawArc(textColor.copy(alpha = 0.28f), -90f, 360f, false, style = stroke)
                drawArc(accent, -90f, 360f * resolved / total, false, style = stroke)
                return@Canvas
            }
            val gap = 12f
            val segmentSweep = (360f / total.coerceAtLeast(1) - gap).coerceAtLeast(1f)
            repeat(total.coerceAtLeast(1)) { index ->
                drawArc(
                    if (index < resolved) accent else textColor.copy(alpha = 0.28f),
                    -90f + index * 360f / total.coerceAtLeast(1),
                    segmentSweep,
                    false,
                    style = stroke,
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(resolved.toString(), style = MaterialTheme.typography.headlineMedium, color = textColor)
                Text(" / $total", style = MaterialTheme.typography.labelLarge, color = textColor)
            }
            Text(
                str(R.string.completed),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = textColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ScaleSampleDialog(target: String, palette: AuditPalette, close: () -> Unit) {
    var filter by rememberSaveable { mutableStateOf("all") }
    var expanded by rememberSaveable { mutableStateOf<Int?>(null) }
    val categories = remember { auditorCategoriesInDesignOrder() }
    // Read-only scenario S77–S79. No sample answers enter the archive.
    val entries = remember(categories) {
        val counts = listOf(3, 6, 5, 2, 8, 6, 9, 7)
        categories.mapIndexed { index, category ->
            category.items.mapIndexed { j, item ->
                val status = if (j < counts.getOrElse(index) { 0 }) {
                    when (j) { 1 -> "fail"; 4 -> "info"; else -> "pass" }
                } else listOf("partial", "warning", "pending", "pending")[(j + index) % 4]
                item to status
            }
        }
    }
    fun resolved(status: String) = status == "pass" || status == "fail" || status == "info"
    fun matches(status: String) = when (filter) {
        "open" -> !resolved(status)
        "findings" -> status == "fail"
        else -> true
    }
    val total = entries.sumOf { it.size }
    val done = entries.sumOf { group -> group.count { resolved(it.second) } }
    val ink = if (palette.panel.luminance() < 0.35f) Color.White else Color(0xFF18262C)
    val options = listOf("all" to R.string.scale_all, "open" to R.string.scale_open, "findings" to R.string.filter_findings)
    val visibleCategories = categories.indices.filter { index -> entries[index].any { matches(it.second) } }
    val list = rememberLazyListState()
    LaunchedEffect(filter) { list.scrollToItem(0) }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        val back = str(R.string.back)
                        IconButton(onClick = close, modifier = Modifier.semantics { contentDescription = back }) { BackGlyph() }
                        Text(str(R.string.audit_full_scope), Modifier.weight(1f).semantics { heading() },
                            style = MaterialTheme.typography.titleLarge)
                    }
                }
                LazyColumn(
                    state = list, modifier = Modifier.widthIn(max = 720.dp).weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    item {
                        Surface(color = palette.panel, shape = RoundedCornerShape(20.dp)) {
                            Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(str(R.string.audit_sample).uppercase(LocalConfiguration.current.locales[0]),
                                        color = palette.accent, style = MaterialTheme.typography.labelSmall)
                                    Text(target, style = MaterialTheme.typography.headlineSmall, color = ink)
                                    Text("${categories.size} MASVS · $total MASWE", color = ink, style = MaterialTheme.typography.bodySmall)
                                }
                                ProgressGauge(done, total, palette.accent, ink)
                            }
                        }
                        Text(str(R.string.scale_sample_note), Modifier.padding(vertical = 16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(8.dp)).padding(4.dp)) {
                            options.forEach { (key, name) ->
                                val active = key == filter
                                Surface(selected = active, onClick = { filter = key; expanded = null },
                                    shape = RoundedCornerShape(6.dp), modifier = Modifier.weight(1f),
                                    color = if (active) MaterialTheme.colorScheme.surface else Color.Transparent) {
                                    Box(Modifier.heightIn(min = 48.dp).padding(4.dp), contentAlignment = Alignment.Center) {
                                        Text(str(name), style = MaterialTheme.typography.labelLarge,
                                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimaryContainer)
                                    }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(str(R.string.scale_domains), color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium)
                            val shown = entries.sumOf { group -> group.count { matches(it.second) } }
                            Text(str(if (filter == "all") R.string.scale_resolved else R.string.scale_matched,
                                if (filter == "all") done else shown), color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    categories.forEachIndexed { index, category ->
                        val group = entries[index]
                        val shown = group.filter { matches(it.second) }
                        val highlights = group.map { if (filter == "all") resolved(it.second) else matches(it.second) }
                        if (shown.isNotEmpty()) {
                            item(key = "scale-domain-${category.titleRes}") {
                                Surface(onClick = { expanded = if (expanded == index) null else index },
                                    color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(
                                        topStart = if (index == visibleCategories.firstOrNull()) 18.dp else 0.dp,
                                        topEnd = if (index == visibleCategories.firstOrNull()) 18.dp else 0.dp,
                                        bottomStart = if (index == visibleCategories.lastOrNull() && expanded != index) 18.dp else 0.dp,
                                        bottomEnd = if (index == visibleCategories.lastOrNull() && expanded != index) 18.dp else 0.dp,
                                    )) {
                                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        DomainIcon(category.titleRes, sample = true)
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(str(categoryNameRes(category.titleRes)), style = MaterialTheme.typography.titleMedium)
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                highlights.forEach { on ->
                                                    Box(Modifier.width(11.dp).height(6.dp).background(
                                                        if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
                                                }
                                            }
                                        }
                                        Text(str(R.string.audit_ratio, highlights.count { it }, group.size),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                                        DecorativeChevron()
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            if (expanded == index) items(shown, key = { "scale-topic-${it.first.meta.masweId}" }) { (item, status) ->
                                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(item.meta.masweId, style = MaterialTheme.typography.labelMedium)
                                        Text(str(topicTitleRes(item)), style = MaterialTheme.typography.bodyMedium)
                                    }
                                    StatusBadge(status)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun com.hasantuncay.mobsec.core.auditor.models.AuditorTree.needsEvidence(audit: AuditRecord) =
    audit.sessions[id]?.answers(this)?.any { it.choice.text in setOf("unsure", "scope_unknown") } == true
