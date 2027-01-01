package com.hasantuncay.mobsec.auditor.contract

import com.hasantuncay.mobsec.core.auditor.models.AuditVerdict
import com.hasantuncay.mobsec.core.auditor.models.Option
import com.hasantuncay.mobsec.core.auditor.models.QuestionNode
import com.hasantuncay.mobsec.core.auditor.models.ResultNode
import com.hasantuncay.mobsec.core.auditor.models.AuditRecord
import com.hasantuncay.mobsec.core.auditor.models.AnnotationEntry
import com.hasantuncay.mobsec.common.architecture.UiStateMarker
import com.hasantuncay.mobsec.common.architecture.UiIntentMarker

/**
 * AuditorContract: app-auditor MVI Durum Makinesi Sözleşmesi.
 * LCE-O (Loading-Content-Empty-Error-Offline) mimarisini uygular.
 */
sealed interface AuditorUiState {
    data object Loading : AuditorUiState
    data class Question(val node: QuestionNode, val breadcrumbs: List<String>) : AuditorUiState
    data class Result(val node: ResultNode, val masweId: String, val verdict: AuditVerdict) : AuditorUiState
    data object Empty : AuditorUiState
    data class Error(val message: String, val canRetry: Boolean = true) : AuditorUiState
    data object Offline : AuditorUiState
}

data class AuditAnswerDraftState(val auditId: String, val treeId: String, val nodeId: String, val entry: AnnotationEntry, val choiceText: String?)

data class AuditArchiveState(
    val records: List<AuditRecord>? = null,
    val busy: Boolean = false,
    val progressMessage: Int? = null,
    val error: Int? = null,
    val inlineError: Boolean = false,
    val notice: Int? = null,
    val draft: AnnotationEntry = AnnotationEntry(""),
    val draftChoiceText: String? = null,
    val activeAuditId: String? = null,
    val activeTreeId: String? = null,
    val activeCategoryId: String? = null,
    val searchOpen: Boolean = false,
    val dashboardQuery: String = "",
    val dashboardTopicFilter: String = "all",
    val categoryTopicFilter: String = "all",
    val draftNodeId: String? = null,
    val createTarget: String = "",
    val createReviewer: String = "",
    val createDraftId: String? = null,
    val createFormRequested: Boolean = false,
    val createFormOpen: Boolean = false,
    val createCloseRequested: Boolean = false,
    val editDetailsOpen: Boolean = false,
    val editDetailsCloseRequested: Boolean = false,
    val createDrafts: List<com.hasantuncay.mobsec.auditor.AuditCreateDraft> = emptyList(),
    val recoveryNotice: Boolean = false,
    val incompatibleTopics: Map<String, Set<String>> = emptyMap(),
    val incompatibleDraftCounts: Map<String, Int> = emptyMap(),
    val draftWriteFailed: Boolean = false,
    val answerDraftWritePending: Boolean = false,
    val createDraftWriteFailed: Boolean = false,
    val createDraftWritePending: Boolean = false,
    val answerDrafts: List<AuditAnswerDraftState> = emptyList(),
) : UiStateMarker

sealed interface AuditArchiveIntent : UiIntentMarker {
    data object Reload : AuditArchiveIntent
    data class DraftChanged(val entry: AnnotationEntry) : AuditArchiveIntent
    data class DraftChoiceChanged(val choiceText: String?) : AuditArchiveIntent
    data class PersistDraft(val auditId: String, val treeId: String, val nodeId: String, val entry: AnnotationEntry) : AuditArchiveIntent
    data class SetActiveLocation(val auditId: String?, val treeId: String?) : AuditArchiveIntent
    data class SetActiveCategory(val categoryId: String?) : AuditArchiveIntent
    data class SetSearchOpen(val open: Boolean) : AuditArchiveIntent
    data class SetDashboardQuery(val query: String) : AuditArchiveIntent
    data class SetDashboardTopicFilter(val filter: String) : AuditArchiveIntent
    data class SetCategoryTopicFilter(val filter: String) : AuditArchiveIntent
    data class SetDraftNode(val nodeId: String?) : AuditArchiveIntent
    data class ShowError(val resourceId: Int?) : AuditArchiveIntent
    data class ShowNotice(val resourceId: Int?) : AuditArchiveIntent
    data class CreateDraftChanged(val id: String, val target: String, val reviewer: String) : AuditArchiveIntent
    data class OpenCreateDraft(val id: String?) : AuditArchiveIntent
    data class ClearCreateDraft(val id: String) : AuditArchiveIntent
    data object RequestCreateForm : AuditArchiveIntent
    data object ConsumeCreateFormRequest : AuditArchiveIntent
    data class SetCreateFormOpen(val open: Boolean) : AuditArchiveIntent
    data object RequestCloseCreateForm : AuditArchiveIntent
    data object ConsumeCloseCreateFormRequest : AuditArchiveIntent
    data class SetEditDetailsOpen(val open: Boolean) : AuditArchiveIntent
    data object RequestCloseEditDetails : AuditArchiveIntent
    data object ConsumeCloseEditDetailsRequest : AuditArchiveIntent
    data object ClearError : AuditArchiveIntent
    data object ClearRecoveryNotice : AuditArchiveIntent
    data object RetryPendingDrafts : AuditArchiveIntent
    data object RetryCreateDraft : AuditArchiveIntent
}

/**
 * Kullanıcı ve sistem tarafından tetiklenen niyetler (Intent).
 */
sealed interface AuditorIntent {
    data class LoadTree(val masweId: String, val storedPath: List<String> = emptyList()) : AuditorIntent
    data class SelectOption(val option: Option) : AuditorIntent
    data object PopBackStack : AuditorIntent
    data object ResetSession : AuditorIntent
    data object Retry : AuditorIntent
}
