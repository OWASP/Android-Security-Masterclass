package com.hasantuncay.mobsec.core.auditor.data

import com.hasantuncay.mobsec.core.auditor.models.AuditorNode
import com.hasantuncay.mobsec.core.auditor.models.AuditorTree
import com.hasantuncay.mobsec.core.auditor.models.Option
import com.hasantuncay.mobsec.core.auditor.models.QuestionNode
import com.hasantuncay.mobsec.core.auditor.models.ResultNode

object StorageAuditorTrees {

    // Resource keys and stable node IDs keep saved decisions independent of the display locale.
    private enum class Outcome { PASS, WARNING, FAIL }

    private fun checklist(number: Int, count: Int): AuditorTree {
        val id = "maswe-000$number"
        val prefix = "m$number"
        val inventory = "${prefix}_inventory"
        val nodes = buildMap<String, AuditorNode> {
            put("q1", QuestionNode(
                text = "${prefix}_scope",
                evidence = inventory,
                options = listOf(
                    Option("scope_yes", "q2"),
                    Option("scope_no", "na"),
                    Option("scope_unknown", "unknown")
                )
            ))
            put("na", ResultNode(status = "info", detail = "info_detail"))
            put("unknown", ResultNode(status = "warning", detail = inventory))
            // Aynı adım ve sonuç için alt ağacı paylaş. Yanıt ayrıntıları seçilen geçişte kalır.
            fun addStep(index: Int, worst: Outcome, previous: Outcome): String {
                val step = index + 2
                val key = if (worst == Outcome.PASS) "q$step" else "q${step}_${worst}_$previous"
                if (containsKey(key)) return key
                if (index == count) {
                    put(key, ResultNode(status = worst.name.lowercase(), detail = "${worst.name.lowercase()}_detail"))
                    return key
                }
                val control = "${prefix}_c${index + 1}"
                fun next(answer: Outcome) = addStep(index + 1, maxOf(worst, answer), answer)
                put(key, QuestionNode(
                    text = "${control}_question",
                    evidence = "${control}_evidence",
                    options = listOf(
                        Option("yes", next(Outcome.PASS)),
                        Option("no", next(Outcome.FAIL), "${control}_action"),
                        Option("unsure", next(Outcome.WARNING))
                    )
                ))
                return key
            }
            addStep(0, Outcome.PASS, Outcome.PASS)
        }
        return AuditorTree(id, "${prefix}_title", "q1", nodes)
    }

    val maswe0001 = checklist(1, 4)
    val maswe0002 = checklist(2, 3)
    val maswe0003 = checklist(3, 4)
    val maswe0004 = checklist(4, 3)
    val maswe0005 = checklist(5, 3)
    val maswe0006 = checklist(6, 4)

    val allStorageTrees: List<AuditorTree> = listOf(
        maswe0001,
        maswe0002,
        maswe0003,
        maswe0004,
        maswe0005,
        maswe0006
    )

    private val treeMap: Map<String, AuditorTree> = allStorageTrees.associateBy { it.id.lowercase() }

    fun getTree(masweId: String): AuditorTree? {
        val normalized = masweId.lowercase().trim()
        return treeMap[normalized]
    }
}
