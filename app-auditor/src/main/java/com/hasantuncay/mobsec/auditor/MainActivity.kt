package com.hasantuncay.mobsec.auditor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(base: android.content.Context) = super.attachBaseContext(base.withAuditLocale())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val preferences = getSharedPreferences("audit_appearance", MODE_PRIVATE)
        setContent {
            var palette by remember {
                mutableStateOf(AuditPalette.fromId(preferences.getString("palette", null)))
            }
            var mode by remember {
                val saved = preferences.getString("mode", null)
                mutableStateOf(AuditMode.entries.find { it.name == saved } ?: AuditMode.SYSTEM)
            }
            var showingAppearance by rememberSaveable { mutableStateOf(false) }
            val dark = mode.isDark(isSystemInDarkTheme())
            val scheme = remember(palette, dark) { palette.scheme(dark) }
            LaunchedEffect(dark) {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            MaterialTheme(colorScheme = scheme, typography = AuditTypography, shapes = AuditShapes) {
                Surface(Modifier.fillMaxSize(), color = scheme.background) {
                    AuditorApp(palette = palette, onAppearance = { showingAppearance = true })
                }
                if (showingAppearance) {
                    AppearanceDialog(
                        palette, mode, dark,
                        onPalette = {
                            palette = it
                            preferences.edit().putString("palette", it.id).apply()
                        },
                        onMode = {
                            mode = it
                            preferences.edit().putString("mode", it.name).apply()
                        },
                        close = { showingAppearance = false },
                    )
                }
            }
        }
    }
}
