package com.hasantuncay.mobsec.auditor.domain

import com.hasantuncay.mobsec.core.auditor.data.StorageAuditorTrees
import com.hasantuncay.mobsec.core.auditor.models.*
import java.time.Instant

val severities = listOf("severity_low", "severity_medium", "severity_high", "severity_critical")

data class ReviewItem(val question: QuestionNode, val choice: Option, val evidence: AnnotationEntry)

fun StoredSession.answers(tree: AuditorTree): List<ReviewItem> {
    require(path.first() == tree.startNode && path.last() in tree.nodes)
    return path.zipWithNext { from, to ->
        val question = tree.nodes.getValue(from) as QuestionNode
        ReviewItem(question, question.options.single { it.next == to }, annotations[from] ?: AnnotationEntry(""))
    }
}

fun AuditorTree.status(session: StoredSession?): String {
    if (session == null) return "pending"
    return (nodes[session.path.last()] as? ResultNode)?.status ?: "partial"
}

data class AuditSummary(val resolved: Int, val counts: Map<String, Int>)

fun AuditRecord.summary(): AuditSummary {
    var resolved = 0
    val counts = mutableMapOf<String, Int>()
    for (tree in StorageAuditorTrees.allStorageTrees) {
        val session = sessions[tree.id] ?: continue
        var missing = false
        for (item in session.answers(tree)) {
            val category = when (item.choice.text) {
                "yes" -> "pass"
                "no" -> "fail"
                "scope_no" -> "info"
                "unsure", "scope_unknown" -> {
                    missing = true
                    "warning"
                }
                else -> continue // A positive scope decision is not a verified control.
            }
            counts[category] = counts.getOrDefault(category, 0) + 1
        }
        if (!missing && tree.nodes[session.path.last()] is ResultNode) resolved++
    }
    return AuditSummary(resolved, counts)
}

object AuditReport {
    // Keep user input on one Markdown line and neutralize HTML and link syntax.
    private fun safe(value: String) = buildString {
        for (ch in value) when (ch) {
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '&' -> append("&amp;")
            in "\\[]()*_\u0060!#|~" -> append('\\').append(ch)
            else -> append(if (ch.isISOControl() || ch.category == CharCategory.FORMAT) ' ' else ch)
        }
    }

    fun render(audit: AuditRecord, text: (String) -> String) = buildString {
        appendLine("# ${text("report")} · ${audit.id}")
        appendLine(text("report_note"))
        fun field(key: String, value: String) = appendLine("- **${text(key)}** — $value")
        field("target", safe(audit.target))
        field("reviewer", safe(audit.reviewer))
        field("created", Instant.ofEpochMilli(audit.createdAt).toString())
        for (tree in StorageAuditorTrees.allStorageTrees) {
            val session = audit.sessions[tree.id]
            val id = tree.id.uppercase()
            appendLine()
            appendLine("## [$id](https://mas.owasp.org/MASWE/MASVS-STORAGE/$id/) · ${text(tree.title)}")
            appendLine("**${text(tree.status(session))}**")
            if (session == null) continue
            field("updated", Instant.ofEpochMilli(session.updatedAt).toString())
            session.answers(tree).forEachIndexed { index, (q, choice, entry) ->
                appendLine()
                appendLine("### $id / K$index · ${text(q.text)}")
                appendLine(text(if (choice.text == "unsure") "warning" else choice.text))
                if (choice.reviewNote.isNotBlank()) {
                    field("severity", text(entry.severity.takeIf { it in severities } ?: "unrated"))
                    field("action", text(choice.reviewNote))
                }
                field("guide", text(q.evidence))
                if (entry.note.isNotBlank()) field("note", safe(entry.note))
                if (entry.sha256.isNotBlank()) field("hash", safe(entry.sha256))
            }
        }
    }
}
