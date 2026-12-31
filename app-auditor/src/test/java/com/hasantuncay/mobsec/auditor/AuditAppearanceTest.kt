package com.hasantuncay.mobsec.auditor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test

class AuditAppearanceTest {
    @Test fun stableIdsAndFallback() {
        assertEquals(7, AuditPalette.entries.map { it.id }.distinct().size)
        for (item in AuditPalette.entries) assertEquals(item, AuditPalette.fromId(item.id))
        assertEquals(AuditPalette.ORIGINAL, AuditPalette.fromId(null))
        assertEquals(AuditPalette.ORIGINAL, AuditPalette.fromId("obsolete"))
    }

    @Test fun explicitModesOverrideSystem() {
        for (dark in listOf(true, false)) {
            assertEquals(dark, AuditMode.SYSTEM.isDark(dark))
            assertTrue(AuditMode.DARK.isDark(dark))
            assertFalse(AuditMode.LIGHT.isDark(dark))
        }
    }

    @Test fun textContrastAcrossPalettes() {
        fun checkPair(foreground: Color, background: Color) {
            val a = foreground.luminance()
            val b = background.luminance()
            val ratio = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
            assertTrue("Contrast $ratio for $foreground on $background", ratio >= 4.5f)
        }
        for (item in AuditPalette.entries) {
            checkPair(item.accent, item.panel)
            for (dark in listOf(true, false)) {
                with(item.scheme(dark)) {
                    assertEquals(item.tones(dark).primary, primary)
                    checkPair(onPrimary, primary)
                    checkPair(onPrimaryContainer, primaryContainer)
                    checkPair(onSurface, surface)
                    checkPair(onSurfaceVariant, surface)
                    checkPair(onBackground, background)
                    checkPair(error, surface)
                }
            }
        }
    }
}
