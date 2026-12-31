package com.hasantuncay.mobsec.attacker.storage

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hasantuncay.mobsec.attacker.theme.AttackerBackground
import com.hasantuncay.mobsec.attacker.theme.AttackerCard
import com.hasantuncay.mobsec.attacker.theme.AttackerGreen
import com.hasantuncay.mobsec.attacker.theme.AttackerRed
import com.hasantuncay.mobsec.attacker.theme.AttackerText
import com.hasantuncay.mobsec.attacker.theme.AttackerTextDim
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.ByteArrayInputStream
import java.io.SequenceInputStream
import java.util.zip.ZipInputStream

private const val VULNERABLE_PACKAGE = "com.hasantuncay.mobsec"
private const val SECURE_PACKAGE = "com.hasantuncay.mobsec.secure"
private const val MAX_ENTRY_BYTES = 8 * 1024 * 1024
private const val MAX_TOTAL_BYTES = 32 * 1024 * 1024
private const val MAX_ENTRIES = 12_000

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MasweApkInspectionScreen(masweId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf("Choose a lab APK or select a test APK to begin a read-only inspection.\n\nOnly finding type, rule ID, and APK entry path are shown. Matching content is never printed.") }
    var scanning by remember { mutableStateOf(false) }

    fun scan(label: String, input: () -> InputStream?) {
        if (scanning) return
        scanning = true
        report = "Inspecting $label…"
        scope.launch {
            try {
                report = try {
                    withContext(Dispatchers.IO) {
                        input()?.use { stream -> inspectApk(stream, masweId) }
                            ?: "APK_NOT_AVAILABLE · $label could not be opened. Check that the app is installed or choose another APK."
                    }
                } catch (error: Exception) {
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    "INSPECTION_ERROR · ${error.javaClass.simpleName}: ${error.message ?: "Unable to read APK"}"
                }
            } finally {
                scanning = false
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scan("selected APK") { context.contentResolver.openInputStream(uri) }
        else report = "SELECTION_CANCELLED · Previous scan result cleared."
    }

    Scaffold(
        containerColor = AttackerBackground,
        topBar = {
            TopAppBar(
                title = { Text("$masweId APK INSPECTION", color = AttackerGreen, fontFamily = FontFamily.Monospace, fontSize = 16.sp) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = AttackerText) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AttackerCard)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Read-only static APK check. A match indicates a possible embedded value; this screen does not prove runtime exposure or test whether a key works.",
                color = AttackerTextDim, fontSize = 13.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { scan("app-vulnerable") { installedApk(context, VULNERABLE_PACKAGE) } }, enabled = !scanning, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = AttackerRed)) { Text("VULNERABLE APK") }
                Button(onClick = { scan("app-secure") { installedApk(context, SECURE_PACKAGE) } }, enabled = !scanning, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = AttackerCard)) { Text("SECURE APK") }
            }
            Button(onClick = { picker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) }, enabled = !scanning, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = AttackerCard)) {
                Icon(Icons.Default.Search, contentDescription = null)
                Spacer(Modifier.padding(horizontal = 4.dp))
                Text("CHOOSE TEST APK")
            }
            Card(colors = CardDefaults.cardColors(containerColor = AttackerCard), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text("MASKED FINDINGS", color = AttackerGreen, fontFamily = FontFamily.Monospace)
                    Spacer(Modifier.height(8.dp))
                    Text(report, color = AttackerText, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun installedApk(context: Context, packageName: String): InputStream? {
    val appInfo = try {
        context.packageManager.getApplicationInfo(packageName, 0)
    } catch (_: PackageManager.NameNotFoundException) {
        return null
    }
    return java.io.File(appInfo.sourceDir).inputStream()
}

private fun inspectApk(input: InputStream, masweId: String): String {
    val indicators = if (masweId == "MASWE-0003") {
        listOf(
            "plaintext_key_material_12345" to "PLAINTEXT_KEY_IMPORT_MARKER",
            "hardcodedaeskey" to "HARDCODED_KEY_FIELD"
        )
    } else {
        listOf(
            "mock_secret_payment_key_sample_insecure_12345" to "MOCK_SECRET_PAYMENT_KEY",
            "cloud_storage_api_key_sample_only" to "CLOUD_STORAGE_API_KEY",
            "backdoor_test_key_sample_443" to "SDK_TEST_KEY",
            "internal-dev-api.masterclass.security" to "STAGING_ENDPOINT",
            "staging_marker_sample_only" to "BUILD_LEFTOVER_MARKER"
        )
    }
    val findings = linkedSetOf<String>()
    var scanned = 0
    var totalBytes = 0
    var truncated = false
    var hasManifest = false
    var hasDex = false
    var invalidDex = false
    var invalidReason: String? = null
    try {
        val prefix = ByteArray(4)
        var prefixSize = 0
        while (prefixSize < prefix.size) {
            val count = input.read(prefix, prefixSize, prefix.size - prefixSize)
            if (count < 0) break
            prefixSize += count
        }
        val isZipLocalHeader = prefixSize == 4 && prefix.contentEquals(byteArrayOf(0x50, 0x4b, 0x03, 0x04))
        if (!isZipLocalHeader) return "INVALID_ARCHIVE · Input is not a readable APK ZIP archive. No clean result was produced."

        ZipInputStream(SequenceInputStream(ByteArrayInputStream(prefix, 0, prefixSize), input).buffered()).use { zip ->
        var entry = zip.nextEntry
        while (entry != null) {
            if (scanned >= MAX_ENTRIES || findings.size >= 100 || totalBytes >= MAX_TOTAL_BYTES) {
                truncated = true
                break
            }
            if (!entry.isDirectory) {
                val bytes = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                val remainingTotal = MAX_TOTAL_BYTES - totalBytes
                val entryLimit = minOf(MAX_ENTRY_BYTES, remainingTotal)
                while (bytes.size() <= entryLimit) {
                    val allowed = minOf(buffer.size, entryLimit + 1 - bytes.size())
                    val count = zip.read(buffer, 0, allowed)
                    if (count < 0) break
                    bytes.write(buffer, 0, count)
                }
                val readBytes = bytes.toByteArray()
                val exceededEntryLimit = readBytes.size > entryLimit
                val contentBytes = if (exceededEntryLimit) readBytes.copyOf(entryLimit) else readBytes
                totalBytes += contentBytes.size
                val content = contentBytes.toString(Charsets.ISO_8859_1)
                val lowered = content.lowercase()
                if (entry.name == "AndroidManifest.xml") hasManifest = true
                if (entry.name.matches(Regex("classes(?:[2-9][0-9]*)?\\.dex"))) {
                    if (hasValidDexHeader(contentBytes)) hasDex = true else invalidDex = true
                }
                indicators.filter { it.first in lowered }.forEach { (_, label) ->
                    val rule = if (masweId == "MASWE-0003") "MASWE0003-APK-KEY-01" else "MASWE0004-APK-SECRET-01"
                    findings += "$rule · POSSIBLE_EMBEDDED_VALUE · $label · ${entry.name}"
                }
                if (exceededEntryLimit) {
                    truncated = true
                    break
                }
            }
            scanned++
            zip.closeEntry()
            entry = zip.nextEntry
        }
        }
    } catch (error: Exception) {
        if (error is kotlinx.coroutines.CancellationException) throw error
        invalidReason = "${error.javaClass.simpleName}: ${error.message ?: "Archive could not be fully read"}"
    }
    return buildString {
        appendLine("RULESET $masweId · scanned $scanned APK entries")
        when {
            invalidReason != null -> appendLine("INVALID_ARCHIVE · Archive validation failed: $invalidReason. No clean result was produced.")
            truncated -> appendLine("LIMIT_REACHED · Scan stopped at the configured entry, byte, or finding cap. No clean result was produced.")
            invalidDex -> appendLine("INVALID_DEX · A classes.dex entry has an invalid or incomplete DEX header. No clean result was produced.")
            !hasManifest || !hasDex -> appendLine("INCOMPLETE_APK · AndroidManifest.xml or classes.dex was not fully inspected. No clean result was produced.")
            else -> {
                appendLine("COMPLETE_APK_SCAN · AndroidManifest.xml and DEX content were inspected; this does not prove absence of all secrets.")
                appendLine("LIMIT · At most $MAX_ENTRY_BYTES bytes per entry, $MAX_TOTAL_BYTES bytes total, and $MAX_ENTRIES entries.")
                if (masweId == "MASWE-0003") {
                    appendLine("SCOPE · Private SharedPreferences are not readable through this APK scan. Log access requires a separately authorized READ_LOGS/ADB environment.")
                }
                if (findings.isEmpty()) appendLine("NO_MATCH · No configured indicator found in the inspected content. This is not proof that the APK has no embedded secrets.")
                else findings.forEach { appendLine(it) }
            }
        }
    }
}

private fun hasValidDexHeader(bytes: ByteArray): Boolean {
    if (bytes.size < 112) return false
    if (bytes[0] != 'd'.code.toByte() || bytes[1] != 'e'.code.toByte() ||
        bytes[2] != 'x'.code.toByte() || bytes[3] != '\n'.code.toByte() ||
        bytes[7] != 0.toByte()
    ) return false
    val version = "${bytes[4].toInt().toChar()}${bytes[5].toInt().toChar()}${bytes[6].toInt().toChar()}"
    if (version.any { !it.isDigit() }) return false
    fun littleEndianInt(offset: Int): Long = (0..3).fold(0L) { value, index ->
        value or ((bytes[offset + index].toLong() and 0xffL) shl (index * 8))
    }
    return littleEndianInt(32) == bytes.size.toLong() &&
        littleEndianInt(36) == 112L &&
        littleEndianInt(40) == 0x12345678L
}
