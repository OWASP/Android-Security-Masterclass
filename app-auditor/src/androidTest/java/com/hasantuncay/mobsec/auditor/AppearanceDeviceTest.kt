package com.hasantuncay.mobsec.auditor

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class AppearanceDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun choosePaletteAndModeIndependently() {
        val preferences = compose.activity.getSharedPreferences("audit_appearance", 0)
        val palette = preferences.getString("palette", null)
        val mode = preferences.getString("mode", null)
        fun node(label: Int) = compose.onNodeWithText(compose.activity.getString(label))
        try {
            node(R.string.appearance).performClick()
            listOf(R.string.appearance_light, R.string.appearance_dark).forEach { modeLabel ->
                node(modeLabel).performScrollTo().performClick()
                AuditPalette.entries.forEach { option ->
                    node(option.label).performScrollTo().performClick().assertIsSelected()
                    node(modeLabel).assertIsSelected()
                }
            }
            node(R.string.audit_palette_rose).performScrollTo().performClick()
            node(R.string.audit_palette_rose).assertIsSelected()
            node(R.string.appearance_dark).performScrollTo().assertIsSelected()
            node(R.string.close).performClick()
            compose.activityRule.scenario.recreate()
            node(R.string.appearance).performClick()
            node(R.string.audit_palette_rose).performScrollTo().assertIsSelected()
            node(R.string.appearance_dark).performScrollTo().assertIsSelected()
            node(R.string.appearance_light).performScrollTo().performClick()
            node(R.string.audit_palette_rose).performScrollTo().assertIsSelected()
            node(R.string.close).performClick()
        } finally {
            preferences.edit().putString("palette", palette).putString("mode", mode).apply()
        }
    }
}
