package com.hasantuncay.mobsec.auditor

import java.util.Locale
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditRecordDateTimeTest {
    @Test fun usesSelectedLanguageInsteadOfProcessDefault() {
        val timestamp = 1797595200000L
        val turkish = auditRecordDateTime(timestamp, Locale.forLanguageTag("tr-TR"))
        val english = auditRecordDateTime(timestamp, Locale.US)

        assertNotEquals(turkish, english)
        assertTrue(turkish.contains("Ara"))
        assertTrue(english.contains("Dec"))
    }
}
