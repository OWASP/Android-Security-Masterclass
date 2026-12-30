package com.hasantuncay.mobsec.auditor

import com.hasantuncay.mobsec.auditor.domain.AuditReport
import com.hasantuncay.mobsec.auditor.domain.summary
import com.hasantuncay.mobsec.core.auditor.data.StorageAuditorTrees
import com.hasantuncay.mobsec.core.auditor.models.AnnotationEntry
import com.hasantuncay.mobsec.core.auditor.models.AuditRecord
import com.hasantuncay.mobsec.core.auditor.models.QuestionNode
import com.hasantuncay.mobsec.core.auditor.models.ResultNode
import com.hasantuncay.mobsec.core.auditor.models.StoredSession
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditReportTest {
    private val audit = AuditRecord("id1", "Demo 1.7", "Deniz", 1700000000000L)
    private val tree = StorageAuditorTrees.maswe0001

    private fun strings(directory: String): Map<String, String> {
        val xml = File("src/main/res/$directory/strings.xml")
        val parser = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }.newDocumentBuilder()
        val entries = parser.parse(xml).getElementsByTagName("string")
        return (0 until entries.length).associate { index ->
            val element = entries.item(index)
            element.attributes.getNamedItem("name").nodeValue to element.textContent
        }
    }

    private val tr by lazy { strings("values-tr") }

    private fun render(record: AuditRecord): String = AuditReport.render(record) { tr.getValue(it) }

    @Test
    fun bothLanguagesCoverAllChecklistKeys() {
        val en = strings("values")
        assertEquals(en.keys, tr.keys)
        val keys = buildSet {
            for (catalog in StorageAuditorTrees.allStorageTrees) {
                add(catalog.title)
                for (node in catalog.nodes.values) {
                    when (node) {
                        is QuestionNode -> {
                            add(node.text)
                            add(node.evidence)
                            node.options.forEach {
                                add(it.text)
                                if (it.reviewNote.isNotEmpty()) add(it.reviewNote)
                            }
                        }
                        is ResultNode -> if (node.detail.isNotEmpty()) add(node.detail)
                    }
                }
            }
        }
        for (key in keys) {
            assertTrue("Missing English translation: $key", !en[key].isNullOrBlank())
            assertTrue("Missing Turkish translation: $key", !tr[key].isNullOrBlank())
        }
        assertFalse(en.getValue(tree.title) == tr.getValue(tree.title))
    }

    private fun path(vararg choices: Int): List<String> {
        val visited = mutableListOf(tree.startNode)
        choices.forEach { index ->
            val question = tree.nodes.getValue(visited.last()) as QuestionNode
            visited += question.options[index].next
        }
        return visited
    }

    private fun report(path: List<String>, notes: Map<String, AnnotationEntry> = emptyMap()): String {
        val session = StoredSession(path, audit.createdAt + 1000L, notes)
        return render(audit.copy(sessions = mapOf(tree.id to session)))
    }

    @Test
    fun emptyAuditIdentifiesTargetReviewerAndEveryUnreviewedArea() {
        val text = render(audit)
        assertTrue(text.contains(audit.target))
        assertTrue(text.contains(audit.reviewer))
        for (id in 1..6) assertTrue(text.contains("MASWE-000$id"))
        assertTrue(text.contains("İncelenmedi"))
        assertFalse(text.contains("Doğrulandı"))
    }

    @Test
    fun terminalVerdictsDistinguishExcludedUnknownAndVerified() {
        assertTrue(report(path(1)).contains("Kapsam dışı"))
        assertTrue(report(path(2)).contains("Kanıt eksik"))
        assertTrue(report(path(0, 0, 0, 0, 0)).contains("Doğrulandı"))
    }

    @Test
    fun mixedAnswersRetainBothFindingsTheirActionsAndEvidenceGap() {
        val path = path(0, 1, 2, 1, 0)
        val digest = "ab".repeat(32)
        val text = report(path, mapOf(
            path[1] to AnnotationEntry("EV012 <script>test</script>", "severity_high", digest),
            path[3] to AnnotationEntry("EV013")
        ))
        for (expected in listOf(
            "Bulgu", "Kanıt eksik", "EV012", "EV013", tr.getValue("severity_high"), digest,
            "Derecelendirilmedi"
        )) assertTrue("Eksik rapor alanı: $expected", text.contains(expected))
        for (step in listOf(1, 3)) {
            val question = tree.nodes.getValue(path[step]) as QuestionNode
            val action = tr.getValue(question.options[1].reviewNote)
            assertTrue("Eksik düzeltme önerisi: $action", text.contains(action))
        }
        assertFalse(text.contains("<script>"))
        assertFalse(text.contains("</script>"))
    }

    @Test
    fun summaryCountsGapsEvenWhenFindingsTakePriority() {
        val mixed = StoredSession(path(0, 1, 2, 1, 0), audit.createdAt)
        val summary = audit.copy(sessions = mapOf(tree.id to mixed)).summary()
        assertEquals(0, summary.resolved)
        assertEquals(2, summary.counts["fail"])
        assertEquals(1, summary.counts["warning"])
        assertEquals(1, summary.counts["pass"])
    }

    @Test
    fun sameRecordUsesRequestedReportLanguage() {
        val en = strings("values")
        val path = path(0, 1, 0, 0, 0)
        val notes = mapOf(path[1] to AnnotationEntry("EV042", "severity_high"))
        val session = StoredSession(path, audit.createdAt + 1000L, notes)
        val record = audit.copy(sessions = mapOf(tree.id to session))
        val english = AuditReport.render(record) { en.getValue(it) }
        val turkish = render(record)
        assertTrue(english.contains(en.getValue("severity_high")))
        assertTrue(turkish.contains(tr.getValue("severity_high")))
        assertFalse(english.contains(tr.getValue("severity_high")))
        assertTrue(english.contains("EV042") && turkish.contains("EV042"))
    }

    @Test
    fun metadataCannotInjectRawHtml() {
        val text = render(audit.copy(target = "<img src=x>", reviewer = "<b>A</b>"))
        assertFalse(text.contains("<img"))
        assertFalse(text.contains("<b>"))
    }
}
