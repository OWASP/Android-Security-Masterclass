// Auditor palette definitions. Use stable ids for saved preferences.
package com.hasantuncay.mobsec.auditor

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color

internal data class AuditTones(
    val base: Color,
    val surface: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val primary: Color,
    val onPrimary: Color,
    val soft: Color,
)

internal enum class AuditPalette(
    val id: String,
    @StringRes val label: Int,
    val panel: Color,
    val accent: Color,
    val light: AuditTones,
    val dark: AuditTones,
) {
    COBALT(
        "cobalt", R.string.audit_palette_cobalt,
        panel = Color(0xFF172957), accent = Color(0xFFB3CBFF),
        light = AuditTones(
            base = Color(0xFFF7F8FA),
            surface = Color(0xFFFFFFFF),
            ink = Color(0xFF181B21),
            muted = Color(0xFF555D6A),
            line = Color(0xFFD6DAE0),
            primary = Color(0xFF2049CD),
            onPrimary = Color(0xFFFFFFFF),
            soft = Color(0xFFE6EDFF),
        ),
        dark = AuditTones(
            base = Color(0xFF15171C),
            surface = Color(0xFF1C2026),
            ink = Color(0xFFF5F6FA),
            muted = Color(0xFFABB2C1),
            line = Color(0xFF363C47),
            primary = Color(0xFF9CB8FF),
            onPrimary = Color(0xFF111D42),
            soft = Color(0xFF242E49),
        ),
    ),
    CARBON(
        "carbon", R.string.audit_palette_carbon,
        panel = Color(0xFF24251C), accent = Color(0xFFFFD547),
        light = AuditTones(
            base = Color(0xFFF8F7F1),
            surface = Color(0xFFFFFFFF),
            ink = Color(0xFF1D1D19),
            muted = Color(0xFF606054),
            line = Color(0xFFDAD9CA),
            primary = Color(0xFF635000),
            onPrimary = Color(0xFFFFFFFF),
            soft = Color(0xFFFFF3B9),
        ),
        dark = AuditTones(
            base = Color(0xFF171815),
            surface = Color(0xFF20211E),
            ink = Color(0xFFF7F7EF),
            muted = Color(0xFFBDBEB3),
            line = Color(0xFF3E4038),
            primary = Color(0xFFFFD547),
            onPrimary = Color(0xFF171815),
            soft = Color(0xFF35311D),
        ),
    ),
    ICE(
        "ice", R.string.audit_palette_ice,
        panel = Color(0xFF10223D), accent = Color(0xFF97D4FF),
        light = AuditTones(
            base = Color(0xFFF2F7FB),
            surface = Color(0xFFFFFFFF),
            ink = Color(0xFF0C1A2C),
            muted = Color(0xFF455F73),
            line = Color(0xFFD2DFEA),
            primary = Color(0xFF125683),
            onPrimary = Color(0xFFFFFFFF),
            soft = Color(0xFFDBEEFF),
        ),
        dark = AuditTones(
            base = Color(0xFF0D192C),
            surface = Color(0xFF15253D),
            ink = Color(0xFFF1F7FF),
            muted = Color(0xFFABBDD5),
            line = Color(0xFF30435E),
            primary = Color(0xFF97D4FF),
            onPrimary = Color(0xFF0A1B32),
            soft = Color(0xFF19344C),
        ),
    ),
    INK(
        "ink", R.string.audit_palette_ink,
        panel = Color(0xFF1A1A1B), accent = Color(0xFFFFFFFF),
        light = AuditTones(
            base = Color(0xFFFAFAF9),
            surface = Color(0xFFFFFFFF),
            ink = Color(0xFF161616),
            muted = Color(0xFF575757),
            line = Color(0xFFD6D5D3),
            primary = Color(0xFF181818),
            onPrimary = Color(0xFFFFFFFF),
            soft = Color(0xFFECEBEA),
        ),
        dark = AuditTones(
            base = Color(0xFF151515),
            surface = Color(0xFF202020),
            ink = Color(0xFFF4F4F4),
            muted = Color(0xFFBDBDBD),
            line = Color(0xFF373737),
            primary = Color(0xFFEFEFEF),
            onPrimary = Color(0xFF141414),
            soft = Color(0xFF2A2A2A),
        ),
    ),
    ROSE(
        "rose", R.string.audit_palette_rose,
        panel = Color(0xFF502D37), accent = Color(0xFFF6BEC6),
        light = AuditTones(
            base = Color(0xFFFCF8F6),
            surface = Color(0xFFFFFEFD),
            ink = Color(0xFF291F23),
            muted = Color(0xFF68575C),
            line = Color(0xFFE4D6D4),
            primary = Color(0xFFA14753),
            onPrimary = Color(0xFFFFFFFF),
            soft = Color(0xFFF5E3E3),
        ),
        dark = AuditTones(
            base = Color(0xFF20191C),
            surface = Color(0xFF2A2226),
            ink = Color(0xFFFFF6F4),
            muted = Color(0xFFD0BABB),
            line = Color(0xFF483439),
            primary = Color(0xFFE6A3A9),
            onPrimary = Color(0xFF30191F),
            soft = Color(0xFF3C272D),
        ),
    ),
    EMBER(
        "ember", R.string.audit_palette_ember,
        panel = Color(0xFF3A2627), accent = Color(0xFFF09A92),
        light = AuditTones(
            base = Color(0xFFFAF8F7),
            surface = Color(0xFFFFFFFF),
            ink = Color(0xFF242224),
            muted = Color(0xFF61595A),
            line = Color(0xFFE2DAD8),
            primary = Color(0xFFA53D3A),
            onPrimary = Color(0xFFFFFFFF),
            soft = Color(0xFFFFE7E3),
        ),
        dark = AuditTones(
            base = Color(0xFF1B1B1D),
            surface = Color(0xFF252527),
            ink = Color(0xFFFBF6F4),
            muted = Color(0xFFC7BCBA),
            line = Color(0xFF413D3F),
            primary = Color(0xFFF09A92),
            onPrimary = Color(0xFF281717),
            soft = Color(0xFF3D2929),
        ),
    ),
    ORIGINAL(
        "original", R.string.audit_palette_original,
        panel = Color(0xFF073A40), accent = Color(0xFF65E5C2),
        light = AuditTones(
            base = Color(0xFFF4F7F8),
            surface = Color(0xFFFFFFFF),
            ink = Color(0xFF152531),
            muted = Color(0xFF556573),
            line = Color(0xFFE0E7E9),
            primary = Color(0xFF006E60),
            onPrimary = Color(0xFFFFFFFF),
            soft = Color(0xFFE6F7F3),
        ),
        dark = AuditTones(
            base = Color(0xFF0C1C23),
            surface = Color(0xFF162932),
            ink = Color(0xFFEDF6F7),
            muted = Color(0xFFAEC1C8),
            line = Color(0xFF2D404A),
            primary = Color(0xFF65E5C2),
            onPrimary = Color(0xFF082A32),
            soft = Color(0xFF123C3B),
        ),
    );

    fun tones(isDark: Boolean) = if (isDark) dark else light

    companion object {
        fun fromId(id: String?) = entries.firstOrNull { it.id == id } ?: ORIGINAL
    }
}
