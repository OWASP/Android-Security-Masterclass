package com.hasantuncay.mobsec.core.auditor.models

import kotlinx.serialization.Serializable

@Serializable
data class AuditRecord(
    val id: String,
    val target: String,
    val reviewer: String,
    val createdAt: Long,
    val sessions: Map<String, StoredSession> = emptyMap()
)

@Serializable
data class StoredSession(
    val path: List<String>,
    val updatedAt: Long,
    val annotations: Map<String, AnnotationEntry> = emptyMap()
)

@Serializable
data class AnnotationEntry(
    val note: String,
    val severity: String = "",
    val sha256: String = "",
    val attachment: String = ""
)
