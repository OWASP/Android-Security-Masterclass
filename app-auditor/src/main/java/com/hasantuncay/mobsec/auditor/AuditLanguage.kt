package com.hasantuncay.mobsec.auditor

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.xmlpull.v1.XmlPullParser
import java.util.Locale

internal fun Context.withAuditLocale(): Context {
    if (Build.VERSION.SDK_INT >= 33) return this
    val tag = getSharedPreferences("audit_appearance", 0).getString("locale", null) ?: return this
    return createConfigurationContext(Configuration(resources.configuration).apply {
        setLocale(Locale.forLanguageTag(tag))
    })
}

private fun Context.auditLocales() = resources.getXml(R.xml.locales_config).use { xml ->
    buildList {
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType == XmlPullParser.START_TAG && xml.name == "locale") {
                add(Locale.forLanguageTag(xml.getAttributeValue("http://schemas.android.com/apk/res/android", "name")))
            }
        }
    }
}

@Composable
internal fun LanguageButton() {
    val activity = LocalContext.current as MainActivity
    val options = remember(activity) { activity.auditLocales() }
    val locales = LocalConfiguration.current.locales
    val current = locales.getFirstMatch(options.map { it.toLanguageTag() }.toTypedArray())
    val active = options.find { it.language == current?.language } ?: options.first { it.language == Locale.ENGLISH.language }
    var open by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.audit_language)
    TextButton(onClick = { open = true }, contentPadding = PaddingValues(horizontal = 6.dp)) {
        Icon(Icons.Outlined.Language, title, Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(active.language.uppercase(Locale.ROOT))
    }
    if (open) LanguageDialog(
        options, active, title, dismiss = { open = false },
        select = { option ->
            open = false
            if (active != option) {
                if (Build.VERSION.SDK_INT >= 33) {
                    activity.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList(option)
                } else {
                    activity.getSharedPreferences("audit_appearance", 0).edit()
                        .putString("locale", option.toLanguageTag()).apply()
                    activity.recreate()
                }
            }
        },
    )
}

@Composable
private fun LanguageDialog(
    options: List<Locale>,
    active: Locale,
    title: String,
    dismiss: () -> Unit,
    select: (Locale) -> Unit,
) {
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val colors = MaterialTheme.colorScheme
        Surface(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = colors.background,
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(shape = MaterialTheme.shapes.extraSmall, color = colors.primaryContainer) {
                        Icon(Icons.Outlined.Translate, null, Modifier.padding(10.dp).size(20.dp), tint = colors.primary)
                    }
                    Box(Modifier.weight(1f)) { DialogHeading(title) }
                    IconButton(onClick = dismiss) { Icon(Icons.Outlined.Close, stringResource(R.string.close)) }
                }
                Text(stringResource(R.string.audit_language_help), style = MaterialTheme.typography.bodyMedium)
                OutlinedCard(Modifier.fillMaxWidth().selectableGroup()) {
                    options.forEachIndexed { index, option ->
                        if (index > 0) HorizontalDivider()
                        val selected = active == option
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                .background(if (selected) colors.primaryContainer else colors.surface)
                                .selectable(selected, role = Role.RadioButton) { select(option) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(option.getDisplayLanguage(option).replaceFirstChar { it.titlecase(option) },
                                Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                                color = if (selected) colors.primary else colors.onSurface)
                            if (selected) Icon(Icons.Outlined.Check, null, tint = colors.primary)
                        }
                    }
                }
                TextButton(onClick = dismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    }
}
