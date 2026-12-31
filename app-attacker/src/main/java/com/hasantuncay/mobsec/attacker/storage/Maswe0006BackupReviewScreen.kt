package com.hasantuncay.mobsec.attacker.storage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hasantuncay.mobsec.attacker.theme.AttackerBackground
import com.hasantuncay.mobsec.attacker.theme.AttackerCard
import com.hasantuncay.mobsec.attacker.theme.AttackerGreen
import com.hasantuncay.mobsec.attacker.theme.AttackerText
import com.hasantuncay.mobsec.attacker.theme.AttackerTextDim

private val backupChecks = listOf(
    "AUTOMATIC / CLOUD BACKUP" to "On the host or test device, trigger the configured Android backup flow, then inspect the authorized backup artifact for the MASWE-0006 fixture. A normal app cannot read cloud backup contents. Record Android version, backup provider, and whether the fixture was present.",
    "LOCAL BACKUP" to "Use only a supported, authorized host backup method on the selected Android version. Legacy adb backup is unavailable on many modern Android releases. Record the command/tool, API level, and artifact result; do not mark a file as extracted from a simulated repository message.",
    "DEVICE-TO-DEVICE TRANSFER" to "Run an actual migration between controlled lab devices using the platform transfer flow. Inspect the destination app state or an authorized transfer artifact for the fixture. Record source and destination API levels and transfer method.",
    "UNENCRYPTED BACKUP DATA" to "After obtaining a backup artifact through one of the host workflows above, inspect its contents with an authorized archive/database tool and determine whether the fixture is plaintext. No backup artifact means NOT CHECKED, not PASS."
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Maswe0006BackupReviewScreen(onBack: () -> Unit) {
    Scaffold(
        containerColor = AttackerBackground,
        topBar = {
            TopAppBar(
                title = { Text("MASWE-0006 BACKUP REVIEW", color = AttackerGreen, fontFamily = FontFamily.Monospace, fontSize = 15.sp) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = AttackerText) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AttackerCard)
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Backup and device-transfer checks run through Android or an authorized host workflow. This attacker app cannot directly extract system backups.", color = AttackerTextDim, fontSize = 13.sp)
            backupChecks.forEach { (title, instructions) ->
                Card(colors = CardDefaults.cardColors(containerColor = AttackerCard), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(title, color = AttackerGreen, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(instructions, color = AttackerText, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                }
            }
            Text("RESULT STATUS: NOT RUN · This guide does not execute or claim a backup test.", color = AttackerTextDim, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        }
    }
}
