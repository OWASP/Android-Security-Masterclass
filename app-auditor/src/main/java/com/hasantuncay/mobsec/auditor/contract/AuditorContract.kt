package com.hasantuncay.mobsec.auditor.contract

import com.hasantuncay.mobsec.core.auditor.models.AuditVerdict
import com.hasantuncay.mobsec.core.auditor.models.Option
import com.hasantuncay.mobsec.core.auditor.models.QuestionNode
import com.hasantuncay.mobsec.core.auditor.models.ResultNode
import com.hasantuncay.mobsec.core.auditor.models.AuditRecord
import com.hasantuncay.mobsec.core.auditor.models.AnnotationEntry
import com.hasantuncay.mobsec.common.architecture.UiStateMarker
import com.hasantuncay.mobsec.common.architecture.UiIntentMarker
import com.hasantuncay.mobsec.common.architecture.UiEffectMarker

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

data class AuditArchiveState(
    val records: List<AuditRecord>? = null,
    val busy: Boolean = false,
    val error: Int? = null,
    val draft: AnnotationEntry = AnnotationEntry(""),
    val activeAuditId: String? = null,
    val activeTreeId: String? = null,
) : UiStateMarker

sealed interface AuditArchiveIntent : UiIntentMarker {
    data object Reload : AuditArchiveIntent
    data class DraftChanged(val entry: AnnotationEntry) : AuditArchiveIntent
    data class PersistDraft(val auditId: String, val treeId: String, val nodeId: String, val entry: AnnotationEntry) : AuditArchiveIntent
    data class SetActiveLocation(val auditId: String?, val treeId: String?) : AuditArchiveIntent
    data object ClearError : AuditArchiveIntent
}

sealed interface AuditArchiveEffect : UiEffectMarker {
    data class Saved(val auditId: String) : AuditArchiveEffect
}

/**
 * Kullanıcı ve sistem tarafından tetiklenen niyetler (Intent).
 */
sealed interface AuditorIntent {
    data class LoadTree(val masweId: String) : AuditorIntent
    data class SelectOption(val option: Option) : AuditorIntent
    data object PopBackStack : AuditorIntent
    data object ResetSession : AuditorIntent
    data object Retry : AuditorIntent
}

/**
 * Tek seferlik yan etkiler (Side Effect).
 */
sealed interface AuditorEffect {
    data object NavigateBack : AuditorEffect
    data class ShowToast(val message: String) : AuditorEffect
    data class SessionCompleted(val masweId: String, val verdict: AuditVerdict) : AuditorEffect
}
