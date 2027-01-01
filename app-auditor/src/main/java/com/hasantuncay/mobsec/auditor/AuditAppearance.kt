package com.hasantuncay.mobsec.auditor

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
internal fun StatusBadge(status: String, inline: Boolean = false) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.35f
    val accessibleLabel = stringResource(labelId(status))
    val (symbol, foreground, background) = when (status) {
        "pass" -> Triple("✓", if (dark) Color(0xFF8DD6B8) else Color(0xFF176144), if (dark) Color(0xFF183A2C) else Color(0xFFE3F3E9))
        "fail" -> Triple("!", MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.errorContainer)
        "warning" -> Triple("!", if (dark) Color(0xFFF6C770) else Color(0xFF855200), if (dark) Color(0xFF3E3016) else Color(0xFFFFF2D7))
        "info" -> Triple("↗", if (dark) Color(0xFFAEC1C8) else Color(0xFF556573), if (dark) Color(0xFF26333A) else Color(0xFFE9EFF2))
        "partial" -> Triple("·", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer)
        else -> Triple("·", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceVariant)
    }
    Surface(
        modifier = Modifier.clearAndSetSemantics { contentDescription = accessibleLabel },
        color = if (inline) Color.Transparent else background,
        contentColor = foreground,
        shape = RoundedCornerShape(50),
    ) {
        Row(Modifier.padding(horizontal = if (inline) 0.dp else 10.dp, vertical = if (inline) 0.dp else 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (inline) {
                val icon = when (status) {
                    "pass" -> Icons.Outlined.CheckCircle
                    "fail" -> Icons.Outlined.ErrorOutline
                    "warning" -> Icons.Outlined.WarningAmber
                    "info" -> Icons.Outlined.RemoveCircleOutline
                    "partial" -> Icons.Outlined.AccessTime
                    else -> Icons.Outlined.RadioButtonUnchecked
                }
                Icon(icon, null, Modifier.size(16.dp))
            } else Text(symbol, style = MaterialTheme.typography.labelMedium)
            Text(stringResource(labelId(status)), style = MaterialTheme.typography.labelMedium)
        }
    }
}

internal enum class AuditMode(@StringRes val label: Int) {
    SYSTEM(R.string.appearance_system),
    LIGHT(R.string.appearance_light),
    DARK(R.string.appearance_dark);

    fun isDark(systemDark: Boolean) = this == DARK || (this == SYSTEM && systemDark)
}

internal fun AuditPalette.scheme(isDark: Boolean): ColorScheme {
    val tones = tones(isDark)
    val defaults = if (isDark) darkColorScheme() else lightColorScheme()
    return with(tones) {
        defaults.copy(
            primary = primary, onPrimary = onPrimary,
            primaryContainer = soft, onPrimaryContainer = primary,
            secondary = muted, onSecondary = surface,
            secondaryContainer = soft, onSecondaryContainer = ink,
            tertiary = primary, onTertiary = onPrimary,
            tertiaryContainer = soft, onTertiaryContainer = primary,
            background = base, onBackground = ink,
            surface = surface, onSurface = ink,
            surfaceVariant = lerp(surface, line, 0.36f), onSurfaceVariant = muted,
            surfaceTint = primary, outline = Color(0xFF76787F), outlineVariant = line,
            surfaceContainerLowest = base, surfaceContainerLow = surface,
            surfaceContainer = lerp(surface, line, 0.12f),
            surfaceContainerHigh = lerp(surface, line, 0.22f),
            surfaceContainerHighest = lerp(surface, line, 0.32f),
            surfaceBright = if (isDark) line else surface,
            surfaceDim = if (isDark) base else line,
            inverseSurface = ink, inverseOnSurface = base,
            inversePrimary = this@scheme.tones(!isDark).primary,
            error = when {
                isDark -> Color(0xFFFF9792)
                this@scheme == AuditPalette.INK -> Color(0xFFC62734)
                else -> Color(0xFFB02331)
            },
            onError = if (isDark) Color(0xFF281717) else Color.White,
        )
    }
}

@Composable
internal fun AppearanceDialog(
    palette: AuditPalette,
    mode: AuditMode,
    dark: Boolean,
    onPalette: (AuditPalette) -> Unit,
    onMode: (AuditMode) -> Unit,
    close: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = close,
        title = { DialogHeading(stringResource(R.string.appearance)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.appearance_mode), style = MaterialTheme.typography.titleSmall)
                Column(Modifier.selectableGroup()) {
                    AuditMode.entries.forEach { item ->
                        PreferenceRow(item.label, mode == item, { onMode(item) })
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Text(stringResource(R.string.appearance_palette), style = MaterialTheme.typography.titleSmall)
                Column(Modifier.selectableGroup()) {
                    AuditPalette.entries.sortedBy { it != AuditPalette.ORIGINAL }.forEach { item ->
                        PreferenceRow(item.label, palette == item, { onPalette(item) }) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                listOf(item.panel, item.accent, item.tones(dark).primary).forEach { color ->
                                    Box(Modifier.size(14.dp, 22.dp).background(color, RoundedCornerShape(3.dp)))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.close)) } }
    )
}

@Composable
private fun PreferenceRow(
    @StringRes label: Int,
    selected: Boolean,
    select: () -> Unit,
    preview: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .selectable(selected, role = Role.RadioButton, onClick = select)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(stringResource(label), Modifier.weight(1f))
        preview()
    }
}


@Composable
internal fun AuditHint(title: String, description: String, glyph: androidx.compose.ui.graphics.vector.ImageVector) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(colors.secondaryContainer),
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Spacer(Modifier.width(3.dp).fillMaxHeight().background(colors.primary))
        Icon(glyph, null, Modifier.padding(top = 16.dp).size(20.dp), tint = colors.primary)
        Column(Modifier.weight(1f).padding(top = 14.dp, bottom = 14.dp, end = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.primary)
            Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onSecondaryContainer)
        }
    }
}
