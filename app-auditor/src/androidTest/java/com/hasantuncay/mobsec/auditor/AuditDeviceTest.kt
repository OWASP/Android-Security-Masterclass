package com.hasantuncay.mobsec.auditor

import android.content.ContextWrapper
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.hasantuncay.mobsec.core.auditor.models.*
import java.io.File
import java.util.UUID
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AuditDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun label(id: Int) = compose.activity.getString(id)
    private fun waitFor(text: String) {
        compose.waitUntil(15000) { compose.onAllNodesWithText(text).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
    }
    private fun click(id: Int) {
        waitFor(label(id))
        val button = compose.onNodeWithText(label(id))
        if (id != R.string.new_audit) button.performScrollTo()
        button.performClick()
    }

    @Test fun findingSurvivesReopening() {
        val target = "Demo-" + UUID.randomUUID().toString().take(8)
        click(R.string.new_audit)
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextInput(target)
        fields[1].performTextInput("Reviewer")
        compose.onNodeWithText(label(R.string.begin)).performClick()
        waitFor("MASWE-0001")
        compose.onNodeWithText("MASWE-0001").performClick()
        click(R.string.scope_yes)
        waitFor(label(R.string.no))
        compose.onNodeWithText(label(R.string.no)).assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("EV-01")
        click(R.string.no)
        click(R.string.severity_high)
        for (q in listOf(R.string.m1_c2_question, R.string.m1_c3_question, R.string.m1_c4_question)) {
            waitFor(label(q))
            click(R.string.unsure)
        }
        waitFor(label(R.string.fail_detail))
        compose.onNodeWithText("EV-01").assertExists()
        compose.onNodeWithText(label(R.string.severity_high)).assertExists()
        compose.activityRule.scenario.recreate()
        waitFor(label(R.string.fail_detail))
        click(R.string.menu)
        waitFor("MASWE-0001")
        compose.onNodeWithText("MASWE-0001").performClick()
        waitFor("EV-01")
        val saved = AuditStore(compose.activity).read().single { it.target == target }
        assertEquals("severity_high", saved.sessions.getValue("maswe-0001").annotations.getValue("q2").severity)
        click(R.string.menu)
        waitFor("MASWE-0001")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label(R.string.delete_audit)))
        compose.onNodeWithText(label(R.string.delete_audit)).performClick()
        compose.onAllNodesWithText(label(R.string.delete_audit)).onLast().performClick()
        waitFor(label(R.string.new_audit))
        assertFalse(AuditStore(compose.activity).read().any { it.target == target })
    }

    @Test fun draftAndLastLocationSurviveActivityRecreation() {
        val target = "Draft-" + UUID.randomUUID().toString().take(8)
        click(R.string.new_audit)
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextInput(target)
        fields[1].performTextInput("Reviewer")
        compose.onNodeWithText(label(R.string.begin)).performClick()
        waitFor("MASWE-0001")
        compose.onNodeWithText("MASWE-0001").performClick()
        click(R.string.scope_yes)
        val draft = "DRAFT-" + UUID.randomUUID().toString().take(8)
        waitFor(label(R.string.m1_c1_question))
        compose.onNode(hasSetTextAction()).performTextInput(draft)
        compose.waitUntil(15000) {
            runCatching {
                AuditStore(compose.activity).read().firstOrNull { it.target == target }
                    ?.sessions?.get("maswe-0001")?.annotations?.get("q2")?.note == draft
            }.getOrDefault(false)
        }

        compose.activityRule.scenario.recreate()
        waitFor(label(R.string.m1_c1_question))
        compose.onNodeWithText(draft).assertExists()

        compose.onNodeWithText(label(R.string.back)).performClick()
        waitFor(label(R.string.dashboard))
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label(R.string.delete_audit)))
        compose.onNodeWithText(label(R.string.delete_audit)).performClick()
        compose.onAllNodesWithText(label(R.string.delete_audit)).onLast().performClick()
        waitFor(label(R.string.new_audit))
    }

    @Test fun catalogSearchShowsAllAreasWithoutOpeningUnimplementedChecklists() {
        val target = "Catalog-" + UUID.randomUUID().toString().take(8)
        click(R.string.new_audit)
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextInput(target)
        fields[1].performTextInput("Reviewer")
        compose.onNodeWithText(label(R.string.begin)).performClick()
        waitFor("MASWE-0001")

        compose.onNodeWithText("MASWE-0001").performScrollTo()
        compose.onNode(hasSetTextAction()).performTextInput("MASWE-0078")
        waitFor("MASWE-0078")
        compose.onNodeWithText("MASWE-0078").assertIsNotEnabled()
        compose.onNodeWithText(label(R.string.topic_not_enabled)).assertExists()

        compose.onNodeWithText(label(R.string.back)).performClick()
        waitFor(label(R.string.new_audit))
    }

    @Test fun encryptedArchiveDetectsDamageAndKeepsAttachmentsOutOfReports() {
        val context = compose.activity
        val dir = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
        val isolated = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir() = dir
        }
        try {
            val model = ArchiveViewModel(context.application)
            compose.waitUntil(15000) { !model.busy }
            val source = File(dir, "sample").apply { writeText("test bytes") }
            compose.runOnIdle { model.attach(Uri.fromFile(source)) }
            compose.waitUntil(15000) { !model.busy }
            val entry = model.draft.copy(note = "REDACTED-123")
            assertEquals(64, entry.sha256.length)
            assertTrue(entry.attachment.isNotEmpty())
            val record = AuditRecord("test", "SAMPLE-TARGET", "Reviewer", 1000,
                mapOf("maswe-0001" to StoredSession(listOf("q1", "na"), 2000, mapOf("q1" to entry))))
            AuditStore(isolated).write(listOf(record))
            assertEquals(record, AuditStore(isolated).read().single())
            val file = File(dir, "reviews.v1")
            assertFalse(file.readBytes().decodeToString().contains(record.target))
            val report = File(dir, "report.md")
            compose.runOnIdle {
                model.prepareReport(record)
                model.export(Uri.fromFile(report), true)
            }
            compose.waitUntil(15000) { !model.busy }
            assertTrue(report.readText().contains(entry.sha256))
            assertFalse(report.readText().contains(entry.attachment))
            val copy = File(dir, "copy")
            compose.runOnIdle {
                model.prepareAttachment(entry)
                model.export(Uri.fromFile(copy), false)
            }
            compose.waitUntil(15000) { !model.busy }
            assertArrayEquals(source.readBytes(), copy.readBytes())
            file.writeBytes(file.readBytes().apply { this[lastIndex] = (last().toInt() xor 1).toByte() })
            assertTrue(runCatching { AuditStore(isolated).read() }.isFailure)
        } finally {
            dir.deleteRecursively()
        }
    }
}
