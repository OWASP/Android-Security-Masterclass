package com.hasantuncay.mobsec.auditor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditPaletteContrastTest {
    @Test fun textFieldOutlineMatchesTheSharedDesignTokenAcrossPalettesAndModes() {
        val expected = Color(0xFF76787F)
        AuditPalette.entries.forEach { palette ->
            listOf(false, true).forEach { isDark ->
                assertEquals("${palette.id} ${if (isDark) "dark" else "light"} outline", expected, palette.scheme(isDark).outline)
            }
        }
    }

    @Test fun semanticTextPairsMeetNormalTextContrastInBothModes() {
        AuditPalette.entries.forEach { palette ->
            listOf(false, true).forEach { isDark ->
                val tones = palette.tones(isDark)
                listOf(
                    "body on background" to (tones.ink to tones.base),
                    "body on surface" to (tones.ink to tones.surface),
                    "secondary text on background" to (tones.muted to tones.base),
                    "secondary text on surface" to (tones.muted to tones.surface),
                    "primary action label" to (tones.onPrimary to tones.primary),
                    "secondary action on dashboard panel" to (palette.accent to palette.panel),
                    "primary text on container" to (tones.primary to tones.soft),
                    "body text on container" to (tones.ink to tones.soft),
                ).forEach { (role, pair) ->
                    val ratio = contrast(pair.first, pair.second)
                    assertTrue(
                        "${palette.id} ${if (isDark) "dark" else "light"} $role contrast is ${"%.2f".format(ratio)}:1",
                        ratio >= 4.5,
                    )
                }
            }
        }
    }

    private fun contrast(foreground: Color, background: Color): Double {
        val values = listOf(foreground.luminance().toDouble(), background.luminance().toDouble()).sortedDescending()
        return (values[0] + 0.05) / (values[1] + 0.05)
    }
}
