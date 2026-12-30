package com.hasantuncay.mobsec.core.auditor

import com.hasantuncay.mobsec.core.auditor.models.AnnotationEntry
import com.hasantuncay.mobsec.core.auditor.models.AuditRecord
import com.hasantuncay.mobsec.core.auditor.models.StoredSession
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class AuditRecordTest {
    @Test
    fun serializationPreservesDraftAndCompletedSessionsWithTheirOwnEvidence() {
        val time = 1700000000000L
        val draft = StoredSession(listOf("q1", "q2"), time + 1, mapOf(
            "q1" to AnnotationEntry("Kapsam\nİşlem geçmişi", "severity_high", "cd".repeat(32), attachment = "evidence01")
        ))
        val excluded = StoredSession(listOf("q1", "na"), time + 2, mapOf(
            "q1" to AnnotationEntry("Harici depolama kullanılmıyor")
        ))
        val audit = AuditRecord("id1", "Demo 1.0", "Deniz", time,
            mapOf("maswe-0001" to draft, "maswe-0002" to excluded))
        assertEquals(audit, Json.decodeFromString<AuditRecord>(Json.encodeToString(audit)))
    }

    @Test
    fun missingOptionalFieldsLoadAsEmptyCollections() {
        val json = """{"id":"id1","target":"Demo","reviewer":"Deniz","createdAt":42}"""
        assertEquals(AuditRecord("id1", "Demo", "Deniz", 42), Json.decodeFromString<AuditRecord>(json))
    }
}
