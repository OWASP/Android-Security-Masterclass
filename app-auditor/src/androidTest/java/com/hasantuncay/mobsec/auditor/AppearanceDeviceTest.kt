package com.hasantuncay.mobsec.auditor

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.semantics.SemanticsProperties
import android.view.WindowManager
import org.junit.Rule
import org.junit.Test

class AppearanceDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun assertSelected(label: Int) {
        val text = compose.activity.getString(label)
        compose.waitUntil(15000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes(atLeastOneRootRequired = false)
                .any { node -> runCatching { node.config[SemanticsProperties.Selected] }.getOrDefault(false) }
        }
        compose.onNodeWithText(text).assertIsSelected()
    }

    @Test fun choosePaletteAndModeIndependently() {
        compose.runOnUiThread {
            compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        compose.waitUntil(15000) { !archive.busy && archive.records != null }
        while (archive.records.orEmpty().isNotEmpty()) {
            val id = requireNotNull(archive.records).first().id
            compose.runOnIdle { archive.delete(id) {} }
            compose.waitUntil(15000) { !archive.busy && archive.records.orEmpty().none { it.id == id } }
        }
        compose.waitUntil(10000) {
            compose.onAllNodes(isRoot(), useUnmergedTree = true)
                .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        val preferences = compose.activity.getSharedPreferences("audit_appearance", 0)
        val palette = preferences.getString("palette", null)
        val mode = preferences.getString("mode", null)
        fun node(label: Int) = compose.onNodeWithText(compose.activity.getString(label))
        try {
            node(R.string.appearance).performClick()
            listOf(R.string.appearance_system, R.string.appearance_light, R.string.appearance_dark).forEach { modeLabel ->
                node(modeLabel).performScrollTo().performClick()
                assertSelected(modeLabel)
                AuditPalette.entries.forEach { option ->
                    node(option.label).performScrollTo().performClick()
                    assertSelected(option.label)
                    assertSelected(modeLabel)
                }
            }
            node(R.string.audit_palette_rose).performScrollTo().performClick()
            assertSelected(R.string.audit_palette_rose)
            assertSelected(R.string.appearance_dark)
            node(R.string.appearance_system).performScrollTo().performClick()
            assertSelected(R.string.appearance_system)
            assertSelected(R.string.audit_palette_rose)
            node(R.string.close).performClick()
            compose.activityRule.scenario.recreate()
            node(R.string.appearance).performClick()
            assertSelected(R.string.audit_palette_rose)
            assertSelected(R.string.appearance_system)
            node(R.string.appearance_dark).performScrollTo().performClick()
            assertSelected(R.string.appearance_dark)
            node(R.string.appearance_light).performScrollTo().performClick()
            assertSelected(R.string.audit_palette_rose)
            node(R.string.close).performClick()
        } finally {
            runCatching { node(R.string.close).performClick() }
            preferences.edit().putString("palette", palette).putString("mode", mode).apply()
        }
    }

    @Test fun appearanceMenuAndPaletteLabelsComeFromLocalizedResources() {
        val appearance = compose.activity.getString(R.string.appearance)
        compose.waitUntil(10000) {
            compose.onAllNodesWithText(appearance).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        compose.onNodeWithText(appearance).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.appearance_mode)).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.appearance_palette)).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.appearance_system)).assertExists()
        AuditPalette.entries.forEach { palette ->
            compose.onNodeWithText(compose.activity.getString(palette.label)).assertExists()
        }
        compose.onNodeWithText(compose.activity.getString(R.string.close)).performClick()
    }
}
