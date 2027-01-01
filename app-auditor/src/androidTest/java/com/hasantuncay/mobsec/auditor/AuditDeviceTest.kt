package com.hasantuncay.mobsec.auditor

import android.content.ContextWrapper
import com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent
import com.hasantuncay.mobsec.core.auditor.data.StorageAuditorTrees
import android.content.ContentValues
import android.app.LocaleManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.os.LocaleList
import android.provider.MediaStore
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import android.view.KeyEvent
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.hasantuncay.mobsec.core.auditor.models.*
import com.hasantuncay.mobsec.auditor.domain.summary
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.security.KeyStore
import java.util.Base64
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestName

class AuditDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val testName = TestName()

    private data class StoredFileDigest(val bytes: Long, val sha256: String)
    private var previousStoredFiles: Map<String, StoredFileDigest> = emptyMap()
    private var previousCaptureFile: String? = null
    private var captureSequence = 0

    private var captureStateLogName = ""
    private var captureStateLogUri: Uri? = null

    @Before fun isolateArchive() {
        compose.runOnUiThread {
            compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        compose.activity.getSystemService(LocaleManager::class.java).applicationLocales =
            LocaleList.forLanguageTags("tr-TR")
        compose.waitUntil(15000) {
            compose.activity.resources.configuration.locales[0].language == "tr"
        }
        compose.waitForIdle()
        val initial = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        compose.waitUntil(15000) { !initial.busy && initial.records != null }
        initial.flushPendingDrafts()
        initial.flushCreateDraft()
        compose.waitUntil(15000) {
            !initial.busy && !initial.uiState.value.answerDraftWritePending &&
                !initial.uiState.value.createDraftWritePending && !initial.uiState.value.draftWriteFailed &&
                !initial.uiState.value.createDraftWriteFailed &&
                draftWriterState(initial).contains("draftStoreDirty=false") &&
                draftWriterState(initial).contains("draftWriteQueued=false") &&
                draftWriterState(initial).contains("draftWriteInFlight=false") &&
                draftWriterState(initial).contains("draftWriteNeedsRetry=false")
        }
        initial.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(null, null))
        val context = compose.activity
        context.getSharedPreferences("audit_navigation", 0).edit().clear().commit()
        context.noBackupFilesDir.listFiles().orEmpty().filter {
            it.name.startsWith("reviews.v1") || it.name.startsWith("review-create-draft.v1") || it.name.startsWith("review-answer-drafts.v1")
        }.forEach { it.delete() }
        compose.activityRule.scenario.recreate()
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        compose.runOnUiThread {
            compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        compose.waitUntil(15000) {
            compose.onAllNodes(isRoot(), useUnmergedTree = true)
                .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        compose.waitUntil(15000) { archive.records != null }
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(null, null))
        archive.processIntent(AuditArchiveIntent.SetCreateFormOpen(false))
        archive.processIntent(AuditArchiveIntent.SetEditDetailsOpen(false))
        archive.processIntent(AuditArchiveIntent.SetSearchOpen(false))
        archive.processIntent(AuditArchiveIntent.SetActiveCategory(null))
        archive.processIntent(AuditArchiveIntent.SetDashboardTopicFilter("all"))
        archive.processIntent(AuditArchiveIntent.SetDashboardQuery(""))
        archive.reload()
        compose.waitUntil(15000) { !archive.busy }
        archive.uiState.value.createDrafts.forEach { draft ->
            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearCreateDraft(draft.id))
        }
        compose.waitUntil(15000) {
            !archive.uiState.value.createDraftWritePending && archive.uiState.value.createDrafts.isEmpty()
        }
        try {
            compose.waitUntil(15000) {
                !archive.busy && archive.records != null && archive.uiState.value.activeAuditId == null &&
                    archive.uiState.value.activeTreeId == null && archive.uiState.value.answerDrafts.isEmpty() &&
                    archive.uiState.value.createDrafts.isEmpty()
            }
        } catch (error: Throwable) {
            throw AssertionError("Archive isolation did not settle: ${archive.uiState.value}; writer=${draftWriterState(archive)}", error)
        }
        captureStateLogName = "maswe-capture-state-${testName.methodName}.jsonl.txt"
        captureStateLogUri = null
        compose.activity.contentResolver.delete(
            MediaStore.Files.getContentUri("external"),
            "${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
            arrayOf(captureStateLogName),
        )
        previousStoredFiles = storedFileDigests()
        previousCaptureFile = null
        captureSequence = 0
    }

    private fun label(id: Int, vararg args: Any) = compose.activity.getString(id, *args)
    private fun draftWriterState(model: ArchiveViewModel): String = listOf(
        "draftStoreDirty", "draftWriteQueued", "draftWriteInFlight", "draftWriteNeedsRetry", "pendingLocation",
    ).joinToString { name ->
        val field = ArchiveViewModel::class.java.getDeclaredField(name).apply { isAccessible = true }
        "$name=${field.get(model)}"
    }
    private fun waitFor(text: String) {
        try {
            compose.waitUntil(15000) { compose.onAllNodesWithText(text).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        } catch (error: Throwable) {
            val roots = compose.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes(atLeastOneRootRequired = false)
            val semantics = roots.indices.joinToString("\n--- root ---\n") {
                runCatching { compose.onAllNodes(isRoot(), useUnmergedTree = true)[it].printToString() }.getOrDefault("<unavailable>")
            }
            val state = runCatching { androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java].uiState.value.toString() }.getOrDefault("<unavailable>")
            throw AssertionError("Missing [$text]. State: $state\nCurrent semantics:\n$semantics", error)
        }
    }
    private fun captureAppContent(fileName: String) {
        val roots = compose.onAllNodes(isRoot(), useUnmergedTree = true)
        val rootNodes = roots.fetchSemanticsNodes(atLeastOneRootRequired = false)
        check(rootNodes.isNotEmpty()) { "Expected an app Compose root while capturing $fileName" }
        val appIndex = rootNodes.indices.maxBy { index ->
            rootNodes[index].boundsInRoot.width * rootNodes[index].boundsInRoot.height
        }
        val image = roots[appIndex].captureToImage().asAndroidBitmap()
        try {
            captureBitmap(fileName, image)
        } finally {
            image.recycle()
        }
    }

    private fun captureDialogContent(fileName: String) {
        val image = compose.onAllNodes(isRoot()).let { rootNodes ->
            val roots = rootNodes.fetchSemanticsNodes()
            check(roots.size >= 2) { "Expected app and dialog Compose roots, found ${roots.size}" }
            val appIndex = roots.indices.maxBy { index ->
                roots[index].boundsInRoot.width * roots[index].boundsInRoot.height
            }
            val appCapture = rootNodes[appIndex].captureToImage().asAndroidBitmap()
            try {
                appCapture.copy(Bitmap.Config.ARGB_8888, true)
            } finally {
                appCapture.recycle()
            }
        }
        var dialog: Bitmap? = null
        try {
            val dialogImage = compose.onAllNodes(isDialog()).onLast().captureToImage().asAndroidBitmap()
            dialog = dialogImage
            val canvas = Canvas(image)
            canvas.drawRect(0f, 0f, image.width.toFloat(), image.height.toFloat(), Paint().apply {
                color = Color.argb(0x52, 0, 0, 0)
            })
            canvas.drawBitmap(
                dialogImage,
                ((image.width - dialogImage.width) / 2f),
                ((image.height - dialogImage.height) / 2f),
                null,
            )
            captureBitmap(fileName, image)
        } finally {
            dialog?.recycle()
            image.recycle()
        }
    }

    private fun captureBitmap(fileName: String, image: Bitmap) {
        recordPersistentState(fileName)
        val run = InstrumentationRegistry.getArguments().getString("captureRun")
        if (run != null && run.matches(Regex("[a-zA-Z0-9_-]+"))) {
            val folder = File(compose.activity.getExternalFilesDir(null), run).apply { mkdirs() }
            File(folder, fileName).outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            return
        }
        val resolver = compose.activity.contentResolver
        val storedName = "${fileName.removeSuffix(".png")}-${UUID.randomUUID().toString().take(8)}.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, storedName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MASWE-Auditor")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = requireNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        try {
            resolver.openOutputStream(uri).use { output ->
                checkNotNull(output)
                check(image.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            assertTrue(resolver.query(uri, arrayOf(MediaStore.Images.Media.SIZE), null, null, null)?.use {
                it.moveToFirst() && it.getLong(0) > 0L
            } == true)
        } catch (error: Throwable) {
            resolver.delete(uri, null, null)
            throw error
        }
    }

    private fun storedFileDigests(): Map<String, StoredFileDigest> {
        val names = setOf("reviews.v1", "review-create-draft.v1", "review-answer-drafts.v1")
        repeat(8) { attempt ->
            try {
                val files = compose.activity.noBackupFilesDir.listFiles().orEmpty()
                    .filter { it.name in names }
                    .sortedBy { it.name }
                val snapshot = files.associate { file ->
                    val digest = MessageDigest.getInstance("SHA-256")
                    var bytes = 0L
                    FileInputStream(file).use { input ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            bytes += count
                            digest.update(buffer, 0, count)
                        }
                    }
                    file.name to StoredFileDigest(bytes, digest.digest().joinToString("") { "%02x".format(it) })
                }
                if (compose.activity.noBackupFilesDir.listFiles().orEmpty()
                        .filter { it.name in names }.map { it.name }.sorted() == files.map { it.name }
                ) return snapshot
            } catch (_: java.io.FileNotFoundException) {
                // AtomicFile can replace the canonical file while a capture is reading it.
            }
            if (attempt < 7) Thread.sleep(25)
        }
        error("Could not read a stable audit-store snapshot while AtomicFile was writing")
    }

    private fun recordPersistentState(fileName: String) {
        val current = storedFileDigests()
        val changed = (previousStoredFiles.keys + current.keys).distinct().filter { previousStoredFiles[it] != current[it] }
        val beforeBytes = previousStoredFiles.values.sumOf { it.bytes }
        val afterBytes = current.values.sumOf { it.bytes }
        val row = JSONObject().apply {
            put("testMethod", testName.methodName)
            put("captureFile", fileName)
            put("sequence", ++captureSequence)
            put("previousCaptureFile", previousCaptureFile ?: JSONObject.NULL)
            put("beforeFiles", storedFilesJson(previousStoredFiles))
            put("afterFiles", storedFilesJson(current))
            put("changedFiles", JSONArray(changed))
            put("beforeBytes", beforeBytes)
            put("afterBytes", afterBytes)
            put("byteDelta", afterBytes - beforeBytes)
            put("accessibleUiRoots", accessibleUiRoots())
        }
        val resolver = compose.activity.contentResolver
        val uri = captureStateLogUri ?: requireNotNull(resolver.insert(
            MediaStore.Files.getContentUri("external"),
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, captureStateLogName)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Documents/MASWE-Auditor/")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            },
        )).also { captureStateLogUri = it }
        resolver.openOutputStream(uri, "wa").use { output ->
            checkNotNull(output).write("${row}\n".toByteArray(Charsets.UTF_8))
        }
        resolver.update(uri, ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
        }, null, null)
        previousStoredFiles = current
        previousCaptureFile = fileName
    }

    private fun storedFilesJson(files: Map<String, StoredFileDigest>) = JSONObject().apply {
        files.forEach { (name, digest) ->
            put(name, JSONObject().put("bytes", digest.bytes).put("sha256", digest.sha256))
        }
    }

    private fun accessibleUiRoots(): JSONArray {
        val roots = compose.onAllNodes(isRoot(), useUnmergedTree = true)
        val count = roots.fetchSemanticsNodes(atLeastOneRootRequired = false).size
        return JSONArray().apply {
            repeat(count) { index -> put(roots[index].printToString()) }
        }
    }

    private fun waitForExternalDocumentPicker() {
        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        compose.waitUntil(10000) {
            ui.rootInActiveWindow?.packageName?.toString()?.contains("documentsui") == true
        }
    }
    private fun pressSystemBack() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
    }
    private fun click(id: Int) {
        waitFor(label(id))
        val button = compose.onAllNodes(hasText(label(id)) and hasClickAction()).onLast()
        if (id != R.string.new_audit) runCatching { button.performScrollTo() }
        button.performClick()
    }
    private fun clickText(text: String) {
        waitFor(text)
        val button = compose.onAllNodes(hasText(text) and hasClickAction()).onLast()
        runCatching { button.performScrollTo() }
        button.performClick()
    }
    private fun waitForCreateForm() {
        compose.waitUntil(10000) {
            compose.onAllNodes(hasSetTextAction(), useUnmergedTree = true)
                .fetchSemanticsNodes(atLeastOneRootRequired = false).size >= 2
        }
    }
    private fun hideKeyboard() {
        val activity = compose.activity
        val token = activity.currentFocus?.windowToken ?: activity.window.decorView.windowToken
        activity.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(token, 0)
        compose.waitForIdle()
    }
    private fun chooseFindingAndOpenSeverity() {
        hideKeyboard()
        compose.onNode(
            hasText(label(R.string.no)) and hasClickAction() and
                SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.RadioButton)
        ).performScrollTo().performClick()
        compose.onNode(
            hasText(label(R.string.no), substring = true) and isSelected() and
                SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.RadioButton)
        ).assertExists()
        compose.waitUntil(10_000) {
            compose.onAllNodes(isDialog()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }
    private fun dismissRecoveryDialogIfVisible() {
        val recovery = compose.onAllNodesWithText(label(R.string.recovery_notice))
            .fetchSemanticsNodes(atLeastOneRootRequired = false)
        if (recovery.isNotEmpty()) click(R.string.close)
    }
    private fun searchAndOpenTopic(id: String) {
        val searchField = hasSetTextAction()
        if (compose.onAllNodes(searchField).fetchSemanticsNodes(atLeastOneRootRequired = false).isEmpty()) {
            compose.onNodeWithContentDescription(label(R.string.search_topics)).performClick()
            compose.waitUntil(10000) {
                compose.onAllNodes(searchField).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
        }
        compose.onNode(hasSetTextAction()).performClick().performTextInput(id)
        waitFor(id)
        val topicCard = hasText(id) and hasClickAction() and hasSetTextAction().not()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(topicCard)
        compose.waitForIdle()
        compose.onNode(topicCard).performScrollTo().performClick()
    }
    private fun startAudit(target: String) {
        click(R.string.new_audit)
        fillAudit(target)
    }

    private fun fillAudit(target: String) {
        waitForCreateForm()
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextInput(target)
        fields[1].performTextInput("Reviewer")
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        compose.waitUntil(10000) { !archive.uiState.value.createDraftWritePending }
        assertEquals(target, archive.uiState.value.createTarget)
        assertEquals("Reviewer", archive.uiState.value.createReviewer)
        assertFalse("create draft write failed: ${archive.uiState.value}", archive.uiState.value.createDraftWriteFailed)
        click(R.string.begin)
        try {
            compose.waitUntil(15000) {
                archive.uiState.value.activeAuditId != null && archive.records.orEmpty().any { it.target == target }
            }
        } catch (error: Throwable) {
            throw AssertionError("create flow did not open: ${archive.uiState.value}", error)
        }
        compose.onNodeWithText(target).assertExists()
    }

    @Test fun findingSurvivesReopening() {
        val target = "Atlas Mobile Android 15"
        startAudit(target)
        androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
            .processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ShowNotice(null))
        compose.waitForIdle()
        captureAppContent("S15-new-audit-dashboard.png")
        compose.onNode(hasText(label(R.string.dashboard)) and isHeading()).assertExists()
        clickText(label(R.string.audit_starttopic) + " · MASWE-0001")
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        try {
            compose.waitUntil(10000) { archive.uiState.value.activeTreeId == "maswe-0001" }
        } catch (error: Throwable) {
            throw AssertionError("Topic did not open; state=${archive.uiState.value}", error)
        }
        compose.onNodeWithText(label(R.string.scope_yes)).assertExists()
        compose.onNodeWithText(label(R.string.scope_no)).assertExists()
        compose.onNodeWithText(label(R.string.scope_unknown)).assertExists()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)).assertExists()
        captureAppContent("S30-scope-decision-pending.png")
        compose.onNodeWithText(label(R.string.save_and_continue)).assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithText(label(R.string.select_decision_required)).assertExists()
        captureAppContent("S35-answer-pending.png")
        click(R.string.scope_yes)
        assertTrue(AuditStore(compose.activity).read().single { it.target == target }.summary().let {
            it.resolved == 0 && it.counts.isEmpty()
        })
        captureAppContent("S40-decision-selected.png")
        compose.onNodeWithText(label(R.string.save_and_continue)).assertIsDisplayed().assertIsEnabled()
        click(R.string.save_and_continue)
        waitFor(label(R.string.no))
        assertEquals(0, AuditStore(compose.activity).read().single { it.target == target }.summary().resolved)
        captureAppContent("S47-answer-saved.png")
        compose.onNodeWithText(label(R.string.no)).assertIsEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("EV-01")
        captureAppContent("S36-answer-note.png")
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ShowNotice(null))
        hideKeyboard()
        compose.onNodeWithContentDescription(label(R.string.back)).performClick()
        waitFor(label(R.string.unsaved_answer_title))
        captureDialogContent("S42-answer-exit-decision.png")
        click(R.string.keep_draft)
        waitFor(label(R.string.dashboard))
        waitFor(label(R.string.answer_draft_saved))
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveCategory("masvs_storage"))
        waitFor(label(R.string.domain_storage))
        compose.onNodeWithText("MASWE-0001").assertExists()
        compose.onNodeWithText(label(R.string.draft_saved)).assertExists()
        captureAppContent("S25-topic-draft-saved.png")
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ShowNotice(null))
        compose.waitForIdle()
        captureAppContent("S24-topic-saved-progress-and-draft.png")
        compose.onNodeWithContentDescription(label(R.string.back)).performClick()
        waitFor(label(R.string.dashboard))
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ShowNotice(null))
        compose.waitForIdle()
        compose.onNodeWithText(label(R.string.audit_resumedraft) + " · MASWE-0001").assertExists()
        captureAppContent("S19-resume-answer-draft.png")
        clickText(label(R.string.audit_resumedraft) + " · MASWE-0001")
        waitFor("EV-01")
        captureAppContent("S43-answer-draft-restored.png")
        chooseFindingAndOpenSeverity()
        compose.onNode(hasText(label(R.string.no), substring = true) and isSelected()).assertExists()
        click(R.string.severity_high)
        compose.onNode(
            hasText(label(R.string.no), substring = true) and
                hasText(label(R.string.severity_high), substring = true) and isSelected()
        ).assertExists()
        captureAppContent("S49-severity-selected.png")
        click(R.string.save_and_continue)
        for (q in listOf(R.string.m1_c2_question, R.string.m1_c3_question, R.string.m1_c4_question)) {
            waitFor(label(q))
            click(R.string.unsure)
            click(R.string.save_and_continue)
        }
        waitFor(label(R.string.fail_detail))
        captureAppContent("S58-finding-result.png")
        compose.onNodeWithContentDescription(label(R.string.fail)).assertExists()
        compose.onNodeWithText("EV-01").assertExists()
        compose.onNodeWithText(label(R.string.severity_high)).assertExists()
        compose.activityRule.scenario.recreate()
        waitFor(label(R.string.fail_detail))
        val saved = AuditStore(compose.activity).read().single { it.target == target }
        assertEquals("severity_high", saved.sessions.getValue("maswe-0001").annotations.getValue("q2").severity)
    }

    @Test fun draftAndLastLocationSurviveActivityRecreation() {
        val target = "Draft-" + UUID.randomUUID().toString().take(8)
        startAudit(target)
        clickText(label(R.string.audit_starttopic) + " · MASWE-0001")
        click(R.string.scope_yes)
        compose.onAllNodes(isSelected()).assertCountEquals(1)
        click(R.string.save_and_continue)
        val draft = "DRAFT-" + UUID.randomUUID().toString().take(8)
        waitFor(label(R.string.m1_c1_question))
        compose.onNode(hasSetTextAction()).assertIsEnabled().performTextInput(draft)
        compose.onNode(hasSetTextAction()).assertTextContains(draft)
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        compose.waitUntil(10000) { archive.draft.note == draft }
        compose.waitUntil(15000) {
            runCatching {
                val audit = AuditStore(compose.activity).read().firstOrNull { it.target == target }
                AuditStore(compose.activity).readAnswerDrafts().any {
                    it.auditId == audit?.id && it.treeId == "maswe-0001" && it.entry.note == draft
                }
            }.getOrDefault(false)
        }
        val evidence = File(compose.activity.cacheDir, "${UUID.randomUUID()}.bin").apply {
            writeBytes("redacted-evidence-sample".toByteArray())
        }
        val auditId = requireNotNull(archive.uiState.value.activeAuditId)
        archive.attach(Uri.fromFile(evidence), auditId, "maswe-0001", "q2")
        compose.waitUntil(15000) {
            !archive.busy && archive.draft.sha256.length == 64 && archive.draft.attachment.isNotEmpty()
        }
        assertEquals(R.string.evidence_attached, archive.uiState.value.notice)
        val attachmentHash = archive.draft.sha256
        compose.waitUntil(15000) { !archive.uiState.value.answerDraftWritePending && !archive.uiState.value.draftWriteFailed }

        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        compose.waitUntil(10000) {
            compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
        waitFor(label(R.string.m1_c1_question))
        compose.onNodeWithText(draft).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.hash_label, attachmentHash)).assertExists()
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        compose.waitUntil(10000) {
            compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        }
        waitFor(label(R.string.m1_c1_question))
        compose.onNodeWithText(draft).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.hash_label, attachmentHash)).assertExists()

        compose.activityRule.scenario.recreate()
        waitFor(label(R.string.m1_c1_question))
        compose.onNodeWithText(draft).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.hash_label, attachmentHash)).assertExists()

        // A newly constructed state owner must restore navigation and the encrypted draft.
        val relaunchedModel = ArchiveViewModel(compose.activity.application)
        compose.waitUntil(15000) { !relaunchedModel.busy && relaunchedModel.records != null }
        assertEquals(target, relaunchedModel.records?.single { it.id == relaunchedModel.uiState.value.activeAuditId }?.target)
        assertEquals("maswe-0001", relaunchedModel.uiState.value.activeTreeId)
        assertEquals("q2", relaunchedModel.uiState.value.draftNodeId)
        assertEquals(draft, relaunchedModel.uiState.value.draft.note)
        assertEquals(attachmentHash, relaunchedModel.uiState.value.draft.sha256)
        assertTrue(relaunchedModel.uiState.value.draft.attachment.isNotEmpty())
        assertTrue(relaunchedModel.uiState.value.answerDrafts.any {
            it.auditId == relaunchedModel.uiState.value.activeAuditId && it.treeId == "maswe-0001" &&
            it.nodeId == "q2" && it.entry.note == draft && it.entry.sha256 == attachmentHash && it.entry.attachment.isNotEmpty()
        })

        compose.onNodeWithText(label(R.string.remove)).performClick()
        waitFor(label(R.string.evidence_removed))
        compose.waitUntil(15000) {
            !archive.uiState.value.answerDraftWritePending && !archive.uiState.value.draftWriteFailed &&
                archive.uiState.value.draft.attachment.isEmpty()
        }
        assertTrue(AuditStore(compose.activity).readAnswerDrafts().any {
            it.auditId == auditId && it.treeId == "maswe-0001" && it.nodeId == "q2" &&
                it.entry.note == draft && it.entry.attachment.isEmpty() && it.entry.sha256.isEmpty()
        })

        compose.waitUntil(10_000) {
            compose.onAllNodes(isRoot()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        waitFor(label(R.string.m1_c1_question))
        compose.onNodeWithContentDescription(label(R.string.back)).performClick()
        click(R.string.keep_draft)
        waitFor(label(R.string.dashboard))
        compose.waitUntil(15000) { archive.uiState.value.notice == R.string.answer_draft_saved }
        compose.waitUntil(15000) { archive.uiState.value.notice == null }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label(R.string.delete_audit)))
        compose.onNodeWithText(label(R.string.delete_audit)).performClick()
        compose.onAllNodesWithText(label(R.string.delete_audit)).onLast().performClick()
        waitFor(label(R.string.new_audit))
        compose.waitUntil(15000) { AuditStore(compose.activity).read().none { it.target == target } }
    }

    @Test fun sameTopicDraftsStayIsolatedAcrossAudits() {
        val firstTarget = "Isolation-A-" + UUID.randomUUID().toString().take(6)
        val secondTarget = "Isolation-B-" + UUID.randomUUID().toString().take(6)
        startAudit(firstTarget)
        clickText(label(R.string.audit_starttopic) + " · MASWE-0001")
        click(R.string.scope_yes)
        click(R.string.save_and_continue)
        waitFor(label(R.string.m1_c1_question))
        compose.onNode(hasSetTextAction()).performTextInput("FIRST-AUDIT-NOTE")
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        compose.waitUntil(15000) {
            archive.uiState.value.answerDrafts.any { it.treeId == "maswe-0001" && it.nodeId == "q2" && it.entry.note == "FIRST-AUDIT-NOTE" }
        }
        compose.onNodeWithContentDescription(label(R.string.back)).performClick()
        click(R.string.keep_draft)
        waitFor(label(R.string.dashboard))
        dismissRecoveryDialogIfVisible()

        // The dashboard menu returns to the archive; its create action opens a fresh form.
        compose.onNodeWithContentDescription(label(R.string.more_actions)).performClick()
        compose.onNodeWithText(label(R.string.new_audit)).performClick()
        compose.waitUntil(10000) { archive.uiState.value.activeAuditId == null }
        waitFor(label(R.string.new_audit))
        compose.waitUntil(10000) { !archive.uiState.value.createFormRequested }
        assertTrue(archive.uiState.value.createDraftId != null)
        assertEquals("", archive.uiState.value.createTarget)
        assertEquals("", archive.uiState.value.createReviewer)
        fillAudit(secondTarget)
        clickText(label(R.string.audit_starttopic) + " · MASWE-0001")
        click(R.string.scope_yes)
        click(R.string.save_and_continue)
        waitFor(label(R.string.m1_c1_question))
        compose.onNode(hasSetTextAction()).performTextInput("SECOND-AUDIT-NOTE")
        compose.waitUntil(15000) {
            archive.uiState.value.answerDrafts.count {
                it.treeId == "maswe-0001" && it.nodeId == "q2" &&
                    it.entry.note in setOf("FIRST-AUDIT-NOTE", "SECOND-AUDIT-NOTE")
            } == 2
        }
        compose.waitUntil(15000) { !archive.uiState.value.answerDraftWritePending && !archive.uiState.value.draftWriteFailed }

        val records = AuditStore(compose.activity).read()
        val firstId = records.single { it.target == firstTarget }.id
        val secondId = records.single { it.target == secondTarget }.id
        val drafts = AuditStore(compose.activity).readAnswerDrafts().filter { it.treeId == "maswe-0001" && it.nodeId == "q2" }
        assertEquals("FIRST-AUDIT-NOTE", drafts.single { it.auditId == firstId }.entry.note)
        assertEquals("SECOND-AUDIT-NOTE", drafts.single { it.auditId == secondId }.entry.note)
    }

    @Test fun editingSavedAnswerCanBeCancelledThenCommitted() {
        val target = "Northstar Wallet Android"
        startAudit(target)
        clickText(label(R.string.audit_starttopic) + " · MASWE-0001")
        click(R.string.scope_yes)
        click(R.string.save_and_continue)
        waitFor(label(R.string.m1_c1_question))
        compose.onNode(hasSetTextAction()).performTextInput("ORIGINAL-EVIDENCE")
        hideKeyboard()
        chooseFindingAndOpenSeverity()
        compose.onAllNodes(isSelected()).assertCountEquals(1)
        click(R.string.severity_high)
        click(R.string.save_and_continue)
        for (q in listOf(R.string.m1_c2_question, R.string.m1_c3_question, R.string.m1_c4_question)) {
            waitFor(label(q))
            click(R.string.unsure)
            click(R.string.save_and_continue)
        }
        waitFor(label(R.string.fail_detail))
        val findingEdit = compose.onAllNodes(hasText(label(R.string.edit_answer)) and hasClickAction())[1]
        findingEdit.performScrollTo()
        findingEdit.performClick()
        waitFor(label(R.string.m1_c1_question))
        waitFor("ORIGINAL-EVIDENCE")
        androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
            .processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ShowNotice(null))
        compose.waitForIdle()
        captureAppContent("S44-answer-editing.png")
        compose.onAllNodes(isDialog()).assertCountEquals(0)
        compose.onNodeWithText(label(R.string.cancel_edit)).assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText(label(R.string.save_and_continue)).assertHeightIsAtLeast(48.dp)
        compose.onNode(hasSetTextAction()).performTextReplacement("CANCELLED-CHANGE")
        hideKeyboard()
        captureAppContent("S45-answer-edit-ready.png")
        compose.onNode(hasText(label(R.string.cancel_edit)) and hasClickAction()).performClick()
        waitFor(label(R.string.discard_edit_prompt))
        compose.onNodeWithText(label(R.string.discard_edit_confirmation_title)).assertExists()
        compose.onNodeWithContentDescription(label(R.string.close)).assertExists()
        compose.onNodeWithText(label(R.string.keep_editing)).assertExists()
        captureDialogContent("S52-edit-discard-confirmation.png")
        compose.onNodeWithText(label(R.string.discard_changes)).performClick()
        waitFor(label(R.string.fail_detail))
        captureAppContent("S46-edit-discarded.png")
        compose.onNodeWithText("ORIGINAL-EVIDENCE").assertExists()

        compose.onAllNodes(hasText(label(R.string.edit_answer)) and hasClickAction())[1].performScrollTo().performClick()
        waitFor(label(R.string.m1_c1_question))
        compose.onNode(hasSetTextAction()).performTextReplacement("UPDATED-EVIDENCE")
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        archive.store.beforeArchiveWrite = { error("injected answer update failure") }
        click(R.string.save_and_continue)
        compose.waitUntil(15000) { archive.uiState.value.inlineError && archive.uiState.value.error == R.string.save_error }
        val failedSave = AuditStore(compose.activity).read().single { it.target == target }
        assertEquals("ORIGINAL-EVIDENCE", failedSave.sessions.getValue("maswe-0001").annotations.getValue("q2").note)
        assertEquals("UPDATED-EVIDENCE", archive.uiState.value.draft.note)
        assertEquals("severity_high", archive.uiState.value.draft.severity)
        captureAppContent("S53-answer-update-error.png")
        archive.store.beforeArchiveWrite = null
        click(R.string.retry_save)
        waitFor(label(R.string.fail_detail))
        captureAppContent("S63-answer-updated.png")
        compose.onNodeWithText("UPDATED-EVIDENCE").assertExists()
        val saved = AuditStore(compose.activity).read().single { it.target == target }
        assertEquals("UPDATED-EVIDENCE", saved.sessions.getValue("maswe-0001").annotations.getValue("q2").note)
        assertEquals("severity_high", saved.sessions.getValue("maswe-0001").annotations.getValue("q2").severity)

        val report = File(compose.activity.cacheDir, "${UUID.randomUUID()}.md")
        compose.runOnIdle { archive.prepareReport(saved); archive.export(Uri.fromFile(report), true) }
        compose.waitUntil(15000) { !archive.busy }
        assertTrue(report.readText().contains("UPDATED-EVIDENCE"))

        compose.runOnIdle { archive.flushPendingDrafts() }
        compose.waitUntil(15000) {
            !archive.uiState.value.answerDraftWritePending && !archive.uiState.value.draftWriteFailed
        }
        compose.runOnIdle {
            archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(saved.id, null))
        }
        try {
            compose.waitUntil(10000) {
                archive.uiState.value.activeTreeId == null && archive.uiState.value.activeAuditId == saved.id &&
                    draftWriterState(archive).contains("pendingLocation=null")
            }
        } catch (error: Throwable) {
            throw AssertionError("Summary route did not restore after draft flush: ${archive.uiState.value}; writer=${draftWriterState(archive)}", error)
        }
        waitFor(label(R.string.export))
        click(R.string.export)
        waitFor(label(R.string.export_note))
        click(R.string.export)
        compose.waitForIdle()
        waitForExternalDocumentPicker()
        pressSystemBack()
        compose.waitUntil(10000) { archive.uiState.value.notice == R.string.export_cancelled }
        assertEquals("UPDATED-EVIDENCE", AuditStore(compose.activity).read().single { it.target == target }
            .sessions.getValue("maswe-0001").annotations.getValue("q2").note)
    }

    @Test fun multipleCreateDraftsRemainSeparateAndCanBeDiscardedIndividually() {
        val first = "Atlas Payments Android"
        val second = "Northstar Retail iOS"
        click(R.string.new_audit)
        compose.onAllNodes(hasSetTextAction())[0].performTextInput(first)
        click(R.string.cancel)
        captureDialogContent("S11-create-exit-decision.png")
        compose.waitUntil(10000) {
            !androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java].uiState.value.createDraftWritePending
        }
        click(R.string.keep_draft)
        waitFor(first)

        click(R.string.new_audit)
        compose.onAllNodes(hasSetTextAction())[0].performTextInput(second)
        click(R.string.cancel)
        compose.waitUntil(10000) {
            !androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java].uiState.value.createDraftWritePending
        }
        click(R.string.keep_draft)
        waitFor(second)
        waitFor(label(R.string.saved_create_drafts))
        compose.onNodeWithText(label(R.string.saved_create_drafts)).assertExists()
        compose.onNodeWithText(first).assertExists()
        compose.onNodeWithText(second).assertExists()
        assertEquals(2, AuditStore(compose.activity).readCreateDrafts().size)
        captureAppContent("S05-multiple-create-drafts.png")

        compose.onNodeWithText(first).performClick()
        waitFor(label(R.string.new_audit))
        captureAppContent("S13-resumed-create-draft.png")
        click(R.string.cancel)
        click(R.string.discard_draft)
        compose.waitUntil(10000) { AuditStore(compose.activity).readCreateDrafts().size == 1 }
        assertFalse(compose.onAllNodesWithText(first).fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithText(second).assertExists()
    }

    @Test fun createFormErrorsFocusFirstMissingFieldAndPreserveInput() {
        val target = "Orion Security Lab"
        compose.onNodeWithText(label(R.string.empty_archive_title)).assertExists()
        captureAppContent("S02-empty-archive.png")
        click(R.string.new_audit)
        captureAppContent("S07-empty-create-form.png")
        compose.onNode(hasText(label(R.string.new_audit)) and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading), useUnmergedTree = true).assertExists()
        click(R.string.begin)
        compose.onAllNodesWithText(label(R.string.required_field)).assertCountEquals(2)
        captureAppContent("S10-required-fields-errors.png")
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].assertIsFocused()

        fields[0].performTextInput(target)
        click(R.string.begin)
        fields[0].assertTextContains(target)
        fields[1].assertIsFocused()
        compose.onNodeWithText(label(R.string.required_field)).assertExists()

        fields[1].performTextInput("Reviewer")
        captureAppContent("S08-filled-create-form.png")
        click(R.string.begin)
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        compose.waitUntil(15000) {
            archive.uiState.value.activeAuditId != null && archive.records.orEmpty().any { it.target == target }
        }
        captureAppContent("S18-create-success.png")
        compose.onNodeWithText(target).assertExists()
    }

    @Test fun createFormInteractiveTargetsMeetFortyEightDpMinimum() {
        click(R.string.new_audit)
        waitForCreateForm()
        val minPx = 48f * compose.activity.resources.displayMetrics.density
        val targets = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue("Create form should expose interactive targets", targets.isNotEmpty())
        targets.forEach { node ->
            val bounds = node.touchBoundsInRoot
            val label = when {
                SemanticsProperties.ContentDescription in node.config ->
                    node.config[SemanticsProperties.ContentDescription].joinToString()
                SemanticsProperties.Text in node.config -> node.config[SemanticsProperties.Text].joinToString()
                else -> "unlabelled ${node.config}"
            }
            assertTrue(
                "$label has ${bounds.width / compose.activity.resources.displayMetrics.density}×${bounds.height / compose.activity.resources.displayMetrics.density} dp; expected both dimensions to be at least 48 dp",
                bounds.width >= minPx && bounds.height >= minPx,
            )
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun createFormSupportsFieldKeyboardTraversalAndValidation() {
        click(R.string.new_audit)
        waitForCreateForm()
        val fields = compose.onAllNodes(hasSetTextAction())
        val target = fields[0]
        val reviewer = fields[1]
        val start = compose.onNode(hasText(label(R.string.begin)) and hasClickAction())

        target.performClick().assertIsFocused()
        target.performKeyInput { pressKey(Key.Tab) }
        reviewer.assertIsFocused()
        start.performClick()

        target.assertIsFocused()
        compose.onAllNodesWithText(label(R.string.required_field)).assertCountEquals(2)
    }

    @Test fun createWriteFailureKeepsFormAndRetriesWithSameAuditId() {
        val target = "Aster Cloud Services"
        click(R.string.new_audit)
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextInput(target)
        fields[1].performTextInput("Reviewer")
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        compose.waitUntil(15000) { !archive.uiState.value.createDraftWritePending }
        archive.store.beforeArchiveWrite = { error("injected create failure") }
        click(R.string.begin)
        waitFor(label(R.string.save_error))
        fields[0].assertTextContains(target)
        fields[1].assertTextContains("Reviewer")
        val createAttemptId = ArchiveViewModel::class.java.getDeclaredField("createAttemptId").apply { isAccessible = true }
            .get(archive) as String
        assertFalse(archive.records.orEmpty().any { it.target == target })
        compose.onNodeWithText(label(R.string.retry_save)).assertIsEnabled()
        captureAppContent("S09-create-write-error.png")
        click(R.string.close)
        archive.store.beforeArchiveWrite = null
        click(R.string.begin)
        compose.waitUntil(15000) { archive.uiState.value.activeAuditId != null && archive.records.orEmpty().any { it.target == target } }
        assertEquals(createAttemptId, archive.records!!.single { it.target == target }.id)
    }

    @Test fun archiveLoadingShowsProgressAndWaitsForRead() {
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        val readStarted = CountDownLatch(1)
        val releaseRead = CountDownLatch(1)
        archive.store.beforeArchiveRead = {
            readStarted.countDown()
            check(releaseRead.await(8, TimeUnit.SECONDS)) { "test did not release archive read" }
        }
        try {
            archive.reload()
            assertTrue("archive read did not start", readStarted.await(5, TimeUnit.SECONDS))
            compose.waitUntil(5000) { archive.busy && archive.uiState.value.progressMessage == R.string.loading }
            compose.onNodeWithText(label(R.string.loading)).assertExists()
            compose.onNodeWithText(label(R.string.new_audit)).assertIsNotEnabled()
            captureDialogContent("S03-archive-loading.png")
        } finally {
            releaseRead.countDown()
            archive.store.beforeArchiveRead = null
        }
        compose.waitUntil(10000) { !archive.busy }
    }

    @Test fun corruptArchiveOffersReadRetryAndKeepsRecoveryLocal() {
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        File(compose.activity.noBackupFilesDir, "reviews.v1").writeBytes("corrupted archive".toByteArray())
        archive.reload()
        compose.waitUntil(15000) { !archive.busy && archive.uiState.value.error == R.string.storage_error }
        compose.onNodeWithText(label(R.string.retry)).assertExists()
        compose.onNodeWithText(label(R.string.close)).assertExists()
        captureAppContent("S04-archive-read-error.png")
        val recovered = AuditRecord(UUID.randomUUID().toString(), "Recovered-archive", "Reviewer", System.currentTimeMillis())
        File(compose.activity.noBackupFilesDir, "reviews.v1").delete()
        archive.store.write(listOf(recovered))
        click(R.string.retry)
        compose.waitUntil(15000) { !archive.busy && archive.records?.singleOrNull()?.id == recovered.id }
        assertEquals(recovered, archive.records!!.single())
    }

    @Test fun completedDashboardShowsNoOutstandingTopicActions() {
        val sessions = com.hasantuncay.mobsec.core.auditor.data.StorageAuditorTrees.allStorageTrees.associate { tree ->
            val path = mutableListOf(tree.startNode)
            val answers = linkedMapOf<String, AnnotationEntry>()
            var nodeId = tree.startNode
            while (true) {
                val node = tree.nodes.getValue(nodeId) as QuestionNode
                val choice = node.options.single { it.text == if (nodeId == tree.startNode) "scope_yes" else "yes" }
                answers[nodeId] = AnnotationEntry("EV-${tree.id}-$nodeId")
                nodeId = choice.next
                path += nodeId
                if (tree.nodes[nodeId] is ResultNode) break
            }
            tree.id to StoredSession(path, System.currentTimeMillis(), answers)
        }
        val record = AuditRecord(UUID.randomUUID().toString(), "All-resolved", "Reviewer", System.currentTimeMillis(), sessions)
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        archive.store.write(listOf(record))
        archive.reload()
        compose.waitUntil(15000) { !archive.busy && archive.records?.singleOrNull()?.id == record.id }
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(record.id, null))
        compose.waitUntil(10000) { archive.uiState.value.activeAuditId == record.id && archive.uiState.value.activeTreeId == null }
        compose.onNodeWithContentDescription(label(R.string.progress_accessibility, 6, 6)).assertExists()
        assertEquals(6, archive.records!!.single().summary().resolved)
        captureAppContent("S16-dashboard-all-resolved.png")
    }

    @Test fun plannedTopicOpensInformationWithoutCreatingSession() {
        val target = "Aster Logistics Android"
        startAudit(target)

        searchAndOpenTopic("MASWE-0078")
        waitFor(label(R.string.planned_topic_note))
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ShowNotice(null))
        compose.onNodeWithText("Secure patterns for MASWE-0078.").assertDoesNotExist()
        compose.waitForIdle()
        captureDialogContent("S29-planned-topic-information.png")
        assertNull(archive.uiState.value.activeTreeId)
        click(R.string.back)
        val record = AuditStore(compose.activity).read().single { it.target == target }
        assertTrue(record.sessions.isEmpty())

        compose.onNodeWithContentDescription(label(R.string.back)).performClick()
        waitFor(label(R.string.dashboard))
    }

    @Test fun searchQueryAndScrollRemainAfterOpeningTopic() {
        val target = "Search-return-" + UUID.randomUUID().toString().take(6)
        startAudit(target)
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetSearchOpen(true))
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetDashboardQuery("MASWE-000"))
        waitFor("MASWE-0001")

        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("MASWE-0006"))
        compose.onNodeWithText("MASWE-0006").assertIsDisplayed().performClick()
        compose.waitUntil(10000) { archive.uiState.value.activeTreeId == "maswe-0006" }
        compose.onNodeWithContentDescription(label(R.string.back)).performClick()
        waitFor(label(R.string.search_topics))
        assertEquals("MASWE-000", archive.uiState.value.dashboardQuery)
        compose.onNodeWithText("MASWE-0006").assertIsDisplayed()
    }

    @Test fun searchFindsDesignAndCatalogTopicNames() {
        startAudit("Search labels")
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        archive.processIntent(AuditArchiveIntent.SetSearchOpen(true))
        archive.processIntent(AuditArchiveIntent.SetDashboardQuery(label(R.string.m1_title)))
        waitFor("MASWE-0001")
        archive.processIntent(AuditArchiveIntent.SetDashboardQuery(label(R.string.topic_0001_title)))
        waitFor("MASWE-0001")
        compose.onNodeWithText(label(R.string.m1_title)).assertExists()
    }

    @Test fun searchAdvancedFilterKeepsQueryAndCanBeCleared() {
        startAudit("Search filters")
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        archive.processIntent(AuditArchiveIntent.SetSearchOpen(true))
        archive.processIntent(AuditArchiveIntent.SetDashboardQuery("MASWE-0001"))
        waitFor("MASWE-0001")
        click(R.string.filter_topics)
        click(R.string.filter_findings)
        waitFor(label(R.string.no_topics_found))
        assertEquals("MASWE-0001", archive.uiState.value.dashboardQuery)
        click(R.string.filter_findings)
        click(R.string.scale_all)
        waitFor("MASWE-0001")
        assertEquals("MASWE-0001", archive.uiState.value.dashboardQuery)
    }

    @Test fun categoryScrollRemainsAfterOpeningTopic() {
        val target = "Category-return-" + UUID.randomUUID().toString().take(6)
        startAudit(target)
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveCategory("masvs_storage"))
        waitFor(label(R.string.domain_storage))
        compose.onNodeWithText(label(R.string.m1_title)).assertExists()

        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("MASWE-0006"))
        compose.onNodeWithText("MASWE-0006").assertIsDisplayed().performClick()
        compose.waitUntil(10000) { archive.uiState.value.activeTreeId == "maswe-0006" }
        compose.onNodeWithContentDescription(label(R.string.back)).performClick()
        waitFor(label(R.string.domain_storage))
        compose.onNodeWithText("MASWE-0006").assertIsDisplayed()
    }

    @Test fun categoryFilterDialogAppliesAndClearsEmptyFilter() {
        startAudit("Category filter")
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        archive.processIntent(AuditArchiveIntent.SetActiveCategory("masvs_storage"))
        waitFor(label(R.string.m1_title))
        click(R.string.scale_all)
        waitFor(label(R.string.filter_topics))
        compose.onAllNodesWithText(label(R.string.scale_all)).onLast().assertIsSelected()
        click(R.string.filter_findings)
        waitFor(label(R.string.no_topics_found))
        assertEquals("findings", archive.uiState.value.categoryTopicFilter)
        click(R.string.clear_filter)
        waitFor(label(R.string.m1_title))
        assertEquals("all", archive.uiState.value.categoryTopicFilter)
    }

    @Test fun dashboardCategoryScrollRemainsAfterReturningFromCategory() {
        val target = "Dashboard-return-" + UUID.randomUUID().toString().take(6)
        startAudit(target)
        compose.onNodeWithText("MASVS-PRIVACY").performScrollTo().assertIsDisplayed().performClick()
        waitFor(label(R.string.domain_privacy))
        compose.onNodeWithContentDescription(label(R.string.back)).performClick()
        waitFor(label(R.string.dashboard))
        compose.onNodeWithText("MASVS-PRIVACY").assertIsDisplayed()
    }

    @Test fun archiveScrollRemainsAfterReturningFromAudit() {
        val firstTarget = "Archive-return-first-" + UUID.randomUUID().toString().take(5)
        val lastTarget = "Archive-return-last-" + UUID.randomUUID().toString().take(5)
        val now = System.currentTimeMillis()
        val records = (0 until 12).map { index ->
            AuditRecord(
                id = "archive-return-$index-${UUID.randomUUID().toString().take(4)}",
                target = when (index) {
                    0 -> firstTarget
                    11 -> lastTarget
                    else -> "Archive-return-$index"
                },
                reviewer = "Review Team",
                createdAt = now + index,
            )
        }
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        archive.store.write(records)
        archive.reload()
        compose.waitUntil(15000) { !archive.busy && archive.records?.size == records.size }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(lastTarget))
        compose.onNodeWithText(lastTarget).assertIsDisplayed().performClick()
        waitFor(label(R.string.dashboard))
        compose.onNodeWithContentDescription(label(R.string.back)).performClick()
        waitFor(label(R.string.new_audit))
        compose.onNodeWithText(lastTarget).assertIsDisplayed()
    }

    @Test fun encryptedArchiveDetectsDamageAndKeepsAttachmentsOutOfReports() {
        val context = compose.activity
        val dir = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
        val isolated = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir() = dir
        }
        try {
            val model = ArchiveViewModel(context.application)
            compose.waitUntil(15000) { !model.busy }
            val source = File(dir, "sample").apply { writeText("test bytes") }
            val attachmentBytes = source.readBytes()
            val entry = AnnotationEntry(
                note = "REDACTED-123\n<script>alert(1)</script> [link](javascript:1)",
                sha256 = MessageDigest.getInstance("SHA-256").digest(attachmentBytes).joinToString("") { "%02x".format(it) },
                attachment = Base64.getEncoder().encodeToString(attachmentBytes),
            )
            assertEquals(64, entry.sha256.length)
            assertTrue(entry.attachment.isNotEmpty())
            val record = AuditRecord("test", "SAMPLE-TARGET", "Reviewer", 1000,
                mapOf("maswe-0001" to StoredSession(listOf("q1", "na"), 2000, mapOf("q1" to entry))))
            AuditStore(isolated).write(listOf(record))
            assertEquals(record, AuditStore(isolated).read().single())
            val file = File(dir, "reviews.v1")
            assertFalse(file.readBytes().decodeToString().contains(record.target))
            val report = File(dir, "report.md")
            compose.runOnIdle {
                model.prepareReport(record)
                model.export(Uri.fromFile(report), true)
            }
            compose.waitUntil(15000) { !model.busy }
            val reportText = report.readText()
            assertTrue(reportText.contains(entry.sha256))
            assertFalse(reportText.contains(entry.attachment))
            assertTrue("report did not neutralize HTML: $reportText", reportText.contains("&lt;script&gt;alert\\(1\\)&lt;/script&gt;"))
            assertTrue(reportText.contains("\\[link\\]\\(javascript:1\\)"))
            assertFalse(reportText.contains("<script>"))
            assertFalse(reportText.contains("\n<script>"))

            model.prepareReport(record)
            model.export(null, true)
            assertEquals(R.string.export_cancelled, model.uiState.value.notice)
            val copy = File(dir, "copy")
            compose.runOnIdle {
                model.prepareAttachment(entry)
                model.export(Uri.fromFile(copy), false)
            }
            compose.waitUntil(15000) { !model.busy }
            assertArrayEquals(source.readBytes(), copy.readBytes())
            model.prepareAttachment(entry)
            model.export(null, false)
            assertEquals(R.string.file_selection_cancelled, model.uiState.value.notice)

            model.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearError)
            model.prepareReport(record)
            model.export(Uri.fromFile(dir), true)
            compose.waitUntil(15000) { !model.busy }
            assertEquals(R.string.export_failure, model.uiState.value.error)
            assertEquals(record, AuditStore(isolated).read().single())

            model.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearError)
            model.prepareAttachment(entry)
            model.export(Uri.fromFile(dir), false)
            compose.waitUntil(15000) { !model.busy }
            assertEquals(R.string.file_error, model.uiState.value.error)
            assertEquals(record, AuditStore(isolated).read().single())
            file.writeBytes(file.readBytes().apply { this[lastIndex] = (last().toInt() xor 1).toByte() })
            assertTrue(runCatching { AuditStore(isolated).read() }.isFailure)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun cancellingOpenDocumentPickerKeepsAnswerDraftAndReportsCancellation() {
        val target = "Northstar Wallet Android"
        startAudit(target)
        clickText(label(R.string.audit_starttopic) + " · MASWE-0001")
        click(R.string.scope_yes)
        click(R.string.save_and_continue)
        waitFor(label(R.string.m1_c1_question))
        compose.onNode(hasSetTextAction()).performTextInput("KEEP-THIS-NOTE")
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        compose.waitUntil(15000) { !archive.uiState.value.answerDraftWritePending }

        click(R.string.attach)
        waitForExternalDocumentPicker()
        pressSystemBack()
        compose.waitUntil(10000) { archive.uiState.value.notice == R.string.file_selection_cancelled }
        assertEquals("KEEP-THIS-NOTE", archive.uiState.value.draft.note)
        assertTrue(archive.uiState.value.draft.attachment.isEmpty())
        assertFalse(archive.uiState.value.draftWriteFailed)
        captureAppContent("S51-document-picker-cancelled.png")
    }

    @Test fun revokedDestinationPermissionReportsErrorAndRetryWritesReportAndEvidence() {
        val context = compose.activity
        val dir = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
        val isolated = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir() = dir
        }
        val bytes = "permission-retry-evidence".toByteArray()
        val entry = AnnotationEntry(
            note = "Keep source while retrying export",
            sha256 = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) },
            attachment = Base64.getEncoder().encodeToString(bytes),
        )
        val record = AuditRecord("permission-retry", "Permission retry target", "Reviewer", 1000,
            mapOf("maswe-0001" to StoredSession(listOf("q1", "na"), 2000, mapOf("q1" to entry))))
        val store = AuditStore(isolated).apply { write(listOf(record)) }
        val permissionGranted = AtomicBoolean(false)
        val model = ArchiveViewModel(context.application, storeOverride = store, outputStreamOverride = { uri, _ ->
            if (!permissionGranted.get()) throw SecurityException("destination permission revoked")
            File(requireNotNull(uri.path)).outputStream()
        })
        val reportUri = Uri.fromFile(File(dir, "report.md"))
        val copyUri = Uri.fromFile(File(dir, "evidence.bin"))
        try {
            compose.waitUntil(15000) { model.records?.singleOrNull()?.id == record.id && !model.busy }

            model.prepareReport(record)
            model.export(reportUri, report = true)
            compose.waitUntil(15000) { !model.busy && model.uiState.value.error == R.string.export_failure }
            assertEquals(record, store.read().single())
            assertFalse(File(requireNotNull(reportUri.path)).exists())

            model.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearError)
            permissionGranted.set(true)
            model.retryExport()
            compose.waitUntil(15000) { !model.busy && model.uiState.value.notice == R.string.export_ok }
            assertTrue(File(requireNotNull(reportUri.path)).readText().contains(record.target))
            assertEquals(record, store.read().single())

            permissionGranted.set(false)
            model.prepareAttachment(entry)
            model.export(copyUri, report = false)
            compose.waitUntil(15000) { !model.busy && model.uiState.value.error == R.string.file_error }
            assertFalse(File(requireNotNull(copyUri.path)).exists())
            assertEquals(entry, store.read().single().sessions.getValue("maswe-0001").annotations.getValue("q1"))

            model.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearError)
            permissionGranted.set(true)
            model.retryExport()
            compose.waitUntil(15000) { !model.busy && model.uiState.value.notice == R.string.file_ok }
            assertArrayEquals(bytes, File(requireNotNull(copyUri.path)).readBytes())
            assertEquals(record, store.read().single())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun cancellingReportDocumentPickerKeepsAuditAndReportsCancellation() {
        val target = "Atlas Payments Android"
        startAudit(target)
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ShowNotice(null))
        compose.waitForIdle()

        click(R.string.export)
        compose.onAllNodes(isDialog()).assertCountEquals(1)
        captureDialogContent("S66-report-confirmation.png")
        click(R.string.export)
        waitForExternalDocumentPicker()
        pressSystemBack()

        waitFor(label(R.string.export_cancelled))
        compose.waitUntil(15000) { !archive.busy }
        assertEquals(target, archive.records?.singleOrNull()?.target)
        assertNull(archive.uiState.value.error)
        captureAppContent("S69-report-cancelled.png")

        val saved = requireNotNull(archive.records).single { it.target == target }
        archive.prepareReport(saved)
        archive.export(Uri.parse("content://missing-report-provider/document/1"), report = true)
        compose.waitUntil(15000) { !archive.busy && archive.uiState.value.error == R.string.export_failure }
        compose.onNodeWithText(label(R.string.retry_save)).assertExists()
        compose.onNodeWithText(label(R.string.audit_markdown)).assertExists()
        compose.onNodeWithText(label(R.string.export_cancelled)).assertDoesNotExist()
        captureDialogContent("S68-report-write-error.png")
        click(R.string.retry_save)
        compose.waitUntil(15000) { !archive.busy && archive.uiState.value.error == R.string.export_failure }
        click(R.string.cancel)
        assertNull(archive.uiState.value.error)

        val draftText = "DRAFT-ONLY-SENTINEL"
        archive.persistDraft(saved, "maswe-0001", "q1", AnnotationEntry(draftText))
        compose.waitUntil(15000) { !archive.uiState.value.answerDraftWritePending }
        click(R.string.export)
        waitFor(label(R.string.export_note_with_drafts))
        compose.onNodeWithText(label(R.string.export_note_with_drafts)).assertExists()
        captureDialogContent("S70-report-excludes-draft.png")
        click(R.string.cancel)
        val report = File(compose.activity.cacheDir, "${UUID.randomUUID()}.md")
        archive.prepareReport(saved)
        archive.export(Uri.fromFile(report), report = true)
        compose.waitUntil(15000) { !archive.busy && archive.uiState.value.notice == R.string.export_ok }
        captureAppContent("S67-report-saved.png")
        val reportText = report.readText()
        assertTrue(reportText.contains(target))
        assertFalse(reportText.contains(draftText))
        assertEquals(saved.id, archive.records!!.single { it.target == target }.id)
    }

    @Test fun appearancePaletteAndModeSurviveActivityRecreation() {
        val preferences = compose.activity.getSharedPreferences("audit_appearance", 0)
        val previousPalette = preferences.getString("palette", null)
        val previousMode = preferences.getString("mode", null)
        try {
            click(R.string.appearance)
            AuditPalette.entries.forEach { palette ->
                compose.onNodeWithText(label(palette.label)).performScrollTo().performClick()
                assertEquals(palette.id, preferences.getString("palette", null))
            }
            AuditMode.entries.forEach { mode ->
                compose.onNodeWithText(label(mode.label)).performScrollTo().performClick()
                assertEquals(mode.name, preferences.getString("mode", null))
            }
            val rose = label(R.string.audit_palette_rose)
            compose.onNodeWithText(rose).performScrollTo().performClick()
            compose.onNodeWithText(label(R.string.appearance_dark)).performScrollTo().performClick()
            click(R.string.close)

            compose.activityRule.scenario.recreate()
            click(R.string.appearance)
            compose.onNodeWithText(rose).performScrollTo().assertIsSelected()
            compose.onNodeWithText(label(R.string.appearance_dark)).performScrollTo().assertIsSelected()
        } finally {
            preferences.edit().apply {
                if (previousPalette == null) remove("palette") else putString("palette", previousPalette)
                if (previousMode == null) remove("mode") else putString("mode", previousMode)
            }.commit()
            compose.activityRule.scenario.recreate()
        }
    }

    @Test fun archiveCreateFlowRemainsUsableAtOneHundredFiftyPercentFontScale() {
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        val density = compose.activity.resources.displayMetrics.density
        val content = compose.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ComposeView
        content.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.5f)) {
                MaterialTheme(colorScheme = AuditPalette.ORIGINAL.scheme(false), typography = AuditTypography, shapes = AuditShapes) {
                    Surface(Modifier.fillMaxSize(), color = AuditPalette.ORIGINAL.scheme(false).background) {
                        AuditorApp(archive = archive, palette = AuditPalette.ORIGINAL, onAppearance = {})
                    }
                }
            }
        }
        val newAudit = label(R.string.new_audit)
        waitFor(newAudit)
        compose.onNodeWithText(newAudit).assertHeightIsAtLeast(48.dp)
        click(R.string.new_audit)
        compose.onNodeWithText(label(R.string.target)).assertExists()
        compose.onNodeWithText(label(R.string.reviewer)).assertExists()
        compose.onNodeWithText(label(R.string.begin)).assertExists()
    }

    @Test fun createFormKeepsPrimaryActionReachableWithKeyboardOpen() {
        click(R.string.new_audit)
        waitForCreateForm()
        val target = compose.onNode(hasSetTextAction() and hasText(label(R.string.target), substring = true))
        target.performClick().assertIsFocused()
        val activity = compose.activity
        val inputMethodManager = activity.getSystemService(InputMethodManager::class.java)
        val focusedView = activity.currentFocus ?: activity.window.decorView
        compose.runOnUiThread {
            inputMethodManager.showSoftInput(focusedView, 0)
        }
        compose.waitUntil(5000) {
            ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        }

        val primary = compose.onNodeWithText(label(R.string.begin)).fetchSemanticsNode()
        compose.onNodeWithText(label(R.string.begin)).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        assertTrue("Primary action must remain a visible, full-size target with the IME open",
            primary.boundsInRoot.height >= 48f * compose.activity.resources.displayMetrics.density)
    }

    @Test fun legacySingleCreateDraftIsReadAndUpgradedToDraftListOnWrite() {
        val dir = File(compose.activity.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
        val isolated = object : ContextWrapper(compose.activity) {
            override fun getNoBackupFilesDir() = dir
        }
        try {
            val store = AuditStore(isolated)
            store.writeCreateDrafts(emptyList()) // Provision the existing encrypted draft key.
            val legacy = AuditCreateDraft("legacy-draft", "Legacy app build", "Reviewer")
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val key = keyStore.getKey("auditor.create-draft.v1", null) as javax.crypto.SecretKey
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val header = "MAD1".toByteArray()
            cipher.updateAAD(header)
            val encrypted = cipher.doFinal(Json.encodeToString(legacy).toByteArray())
            File(dir, "review-create-draft.v1").writeBytes(header + cipher.iv + encrypted)

            assertEquals(listOf(legacy), store.readCreateDrafts())
            val newer = AuditCreateDraft("new-draft", "Current app build", "Reviewer")
            store.writeCreateDrafts(listOf(legacy, newer))
            assertEquals(listOf(legacy, newer), store.readCreateDrafts())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun dashboardOverflowKeepsEditAndNewAuditActionsReachable() {
        val original = "Aster Payment Services"
        val updated = "Aster Payment Services QA"
        startAudit(original)
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        compose.waitUntil(15000) { !archive.busy }
        compose.onNodeWithContentDescription(label(R.string.more_actions)).performClick()
        click(R.string.edit_details)
        waitFor(label(R.string.edit_details))
        captureAppContent("S12-edit-audit-details.png")
        compose.onNode(hasSetTextAction() and hasText(label(R.string.target), substring = true))
            .performTextReplacement(updated)
        compose.onNode(hasSetTextAction() and hasText(label(R.string.reviewer), substring = true))
            .performTextReplacement("Review Team")
        click(R.string.save_changes)
        waitFor(updated)
        compose.waitUntil(15000) {
            AuditStore(compose.activity).read().any { it.target == updated && it.reviewer == "Review Team" }
        }
        captureAppContent("S20-audit-details-updated.png")

        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ShowNotice(null))
        val updatedRecord = requireNotNull(archive.records).single { it.target == updated && it.reviewer == "Review Team" }
        compose.onNodeWithContentDescription(label(R.string.more_actions)).performClick()
        click(R.string.record_details)
        waitFor(label(R.string.record_id))
        compose.onAllNodesWithText(updated).assertCountEquals(2)
        compose.onAllNodesWithText("Review Team").assertCountEquals(2)
        compose.onNodeWithText(updatedRecord.id).assertExists()
        compose.onNodeWithText(auditRecordDateTime(updatedRecord.createdAt, compose.activity.resources.configuration.locales[0])).assertExists()
        captureDialogContent("S17-record-details.png")
        click(R.string.close)
        compose.onAllNodes(isDialog()).assertCountEquals(0)
        assertEquals(updated, archive.records?.singleOrNull()?.target)

        compose.onNodeWithContentDescription(label(R.string.more_actions)).performClick()
        click(R.string.scale_sample_open)
        waitFor(label(R.string.audit_full_scope))
        waitFor(label(R.string.scale_domains))
        waitFor(label(R.string.scale_resolved, 46))
        captureDialogContent("S77-scale-all.png")
        compose.onNodeWithText(label(R.string.scale_open)).performClick()
        compose.onNodeWithText(label(R.string.scale_open)).assertIsSelected()
        waitFor(label(R.string.audit_ratio, 4, 10))
        captureDialogContent("S78-scale-open-filter.png")
        compose.onNodeWithText(label(R.string.filter_findings)).performClick()
        compose.onNodeWithText(label(R.string.filter_findings)).assertIsSelected()
        waitFor(label(R.string.audit_ratio, 1, 6))
        waitFor(label(R.string.audit_ratio, 1, 11))
        captureDialogContent("S79-scale-findings-filter.png")
        compose.onAllNodesWithContentDescription(label(R.string.back)).onLast().performClick()

        compose.onNodeWithContentDescription(label(R.string.more_actions)).performClick()
        compose.onNodeWithText(label(R.string.new_audit)).performClick()
        compose.waitUntil(10000) { archive.uiState.value.activeAuditId == null }
        waitFor(label(R.string.new_audit))
        compose.onNode(hasSetTextAction() and hasText(label(R.string.target), substring = true)).assertExists()
        compose.onNode(hasSetTextAction() and hasText(label(R.string.reviewer), substring = true)).assertExists()
        assertEquals("", archive.uiState.value.createTarget)
        assertEquals("", archive.uiState.value.createReviewer)
    }

    @Test fun deletingAuditShowsSuccessAndPreservesOtherAudit() {
        val target = "Northstar Retail Android"
        val survivor = "Atlas Payments Android"
        startAudit(target)
        compose.onNodeWithContentDescription(label(R.string.more_actions)).performClick()
        startAudit(survivor)
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        compose.waitUntil(15000) { !archive.busy && archive.records.orEmpty().any { it.target == target } && archive.records.orEmpty().any { it.target == survivor } }
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ShowNotice(null))

        val targetId = requireNotNull(archive.records).single { it.target == target }.id
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(targetId, null))
        waitFor(label(R.string.dashboard))
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label(R.string.delete_audit)))
        compose.onNodeWithText(label(R.string.delete_audit)).performClick()
        waitFor(label(R.string.delete_prompt, target))
        compose.onNode(hasText(target) and hasAnyAncestor(isDialog())).assertExists()
        compose.onNode(hasText("Reviewer", substring = true) and hasAnyAncestor(isDialog())).assertExists()
        captureDialogContent("S74-delete-confirmation.png")
        click(R.string.cancel)
        compose.onAllNodes(isDialog()).assertCountEquals(0)
        assertTrue(AuditStore(compose.activity).read().any { it.target == target })
        assertNull(archive.uiState.value.notice)
        captureAppContent("S76-delete-cancelled.png")

        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label(R.string.delete_audit)))
        compose.onNodeWithText(label(R.string.delete_audit)).performClick()
        waitFor(label(R.string.delete_prompt, target))
        archive.store.beforeArchiveWrite = { error("injected delete failure") }
        compose.onAllNodesWithText(label(R.string.delete_audit)).onLast().performClick()
        waitFor(label(R.string.save_error))
        assertTrue(AuditStore(compose.activity).read().any { it.target == target })
        assertEquals(targetId, archive.uiState.value.activeAuditId)
        captureDialogContent("S75-delete-error.png")
        click(R.string.close)
        archive.store.beforeArchiveWrite = null
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label(R.string.delete_audit)))
        compose.onNodeWithText(label(R.string.delete_audit)).performClick()
        waitFor(label(R.string.delete_prompt, target))
        compose.onAllNodesWithText(label(R.string.delete_audit)).onLast().performClick()

        compose.waitUntil(15000) {
            !archive.busy && archive.records.orEmpty().none { it.target == target } && archive.records.orEmpty().any { it.target == survivor }
        }
        waitFor(label(R.string.audit_deleted))
        assertTrue(AuditStore(compose.activity).read().any { it.target == survivor })
        assertFalse(AuditStore(compose.activity).read().any { it.target == target })
        captureAppContent("S06-audit-deleted.png")
    }

    @Test fun resetTopicRequiresConfirmationAndPreservesDraftWhenCancelled() {
        val target = "Aster Wallet Android"
        startAudit(target)
        clickText(label(R.string.audit_starttopic) + " · MASWE-0001")
        click(R.string.scope_yes)
        click(R.string.save_and_continue)
        waitFor(label(R.string.m1_c1_question))
        val note = "Bu not iptalde korunmalı."
        compose.onNode(hasSetTextAction()).performTextInput(note)
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        compose.waitUntil(15000) { archive.uiState.value.draft.note == note && !archive.uiState.value.answerDraftWritePending }

        click(R.string.restart)
        waitFor(label(R.string.reset_prompt, "MASWE-0001"))
        compose.onNode(hasText(label(R.string.m1_title)) and hasAnyAncestor(isDialog())).assertExists()
        captureDialogContent("S71-reset-confirmation.png")
        click(R.string.cancel)
        compose.onAllNodes(isDialog()).assertCountEquals(0)
        waitFor(label(R.string.m1_c1_question))
        compose.onNode(hasSetTextAction()).assertTextContains(note)
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ShowNotice(null))
        compose.waitForIdle()
        captureAppContent("S73-reset-cancelled.png")

        click(R.string.restart)
        waitFor(label(R.string.reset_prompt, "MASWE-0001"))
        archive.store.beforeArchiveWrite = { error("injected reset failure") }
        click(R.string.reset_confirm_action)
        waitFor(label(R.string.save_error))
        assertEquals(note, archive.draft.note)
        assertNotNull(AuditStore(compose.activity).read().single { it.target == target }.sessions["maswe-0001"])
        captureDialogContent("S72-reset-error.png")
        click(R.string.close)
        waitFor(label(R.string.m1_c1_question))
        archive.store.beforeArchiveWrite = null
        click(R.string.restart)
        waitFor(label(R.string.reset_prompt, "MASWE-0001"))
        click(R.string.reset_confirm_action)
        waitFor(label(R.string.scope_yes))
        compose.waitUntil(15000) {
            archive.uiState.value.notice == R.string.audit_reset &&
                !archive.uiState.value.answerDraftWritePending && archive.draft.note.isEmpty()
        }
        val resetRecord = AuditStore(compose.activity).read().single { it.target == target }
        assertNull(resetRecord.sessions["maswe-0001"])
        assertFalse(AuditStore(compose.activity).readAnswerDrafts().any { it.auditId == resetRecord.id && it.treeId == "maswe-0001" })
        captureAppContent("S34-topic-reset-success.png")
    }

    @Test fun outOfScopeRequiresReasonAndFinishesAsInformation() {
        val target = "Orion Security Lab"
        startAudit(target)
        clickText(label(R.string.audit_starttopic) + " · MASWE-0001")
        waitFor(label(R.string.scope_no))
        click(R.string.scope_no)
        compose.onNodeWithText(label(R.string.save_and_continue)).assertIsNotEnabled()
        compose.onNodeWithText(label(R.string.note)).assertExists()
        val reason = "Bu sürümde ilgili veri akışı yok."
        compose.onNode(hasSetTextAction()).performTextInput(reason)
        compose.onNodeWithText(label(R.string.save_and_continue)).assertIsEnabled()
        hideKeyboard()
        androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
            .processIntent(AuditArchiveIntent.ShowNotice(null))
        captureAppContent("S31-out-of-scope-with-reason.png")
        click(R.string.save_and_continue)
        waitFor(label(R.string.info_detail))
        compose.onNodeWithText(reason).assertExists()
        val record = AuditStore(compose.activity).read().single { it.target == target }
        assertEquals(1, record.summary().resolved)
        assertEquals(1, record.summary().counts["info"])
        captureAppContent("S61-out-of-scope-result.png")
    }

    @Test fun incompatibleSavedTopicKeepsAuditAndOffersRecoveryNotice() {
        val target = "Compatibility Review Android"
        val id = "compatibility-review-audit"
        val incompatibleTreeId = "maswe-0006"
        val record = AuditRecord(
            id = id,
            target = target,
            reviewer = "Reviewer",
            createdAt = System.currentTimeMillis(),
            sessions = mapOf(incompatibleTreeId to StoredSession(path = listOf("removed-node"), updatedAt = System.currentTimeMillis())),
        )
        AuditStore(compose.activity).write(listOf(record))
        val incompatibleDraft = StoredAnswerDraft(id, incompatibleTreeId, "removed-node", AnnotationEntry("Keep this draft"))
        AuditStore(compose.activity).writeAnswerDrafts(listOf(incompatibleDraft))
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(id, incompatibleTreeId))
        archive.reload()
        compose.waitUntil(15000) { !archive.busy && archive.records?.any { it.id == id } == true }
        waitFor(label(R.string.incompatible_topic))
        compose.onNodeWithContentDescription(label(R.string.open_topic_reference, "MASWE-0006")).assertExists()
        assertEquals(1, archive.uiState.value.incompatibleDraftCounts[id])
        val recovered = archive.records!!.single { it.id == id }
        assertTrue(recovered.sessions.isEmpty())
        archive.updateDetails(recovered, "Updated compatibility review", "Reviewer") { }
        compose.waitUntil(15000) { !archive.busy && archive.records?.singleOrNull()?.target == "Updated compatibility review" }
        val afterUnrelatedWrite = AuditStore(compose.activity).readRecovering()
        assertEquals("Unrelated writes must retain the incompatible session", 1, afterUnrelatedWrite.discardedSessionCount)
        assertTrue("The incompatible draft must survive loading and metadata changes",
            AuditStore(compose.activity).readAnswerDrafts().contains(incompatibleDraft))
        val conflicting = archive.records!!.single { it.id == id }.copy(
            sessions = mapOf(incompatibleTreeId to StoredSession(path = listOf("different-node"), updatedAt = System.currentTimeMillis())),
        )
        assertTrue("An incompatible session must not be overwritten", runCatching {
            AuditStore(compose.activity).write(listOf(conflicting))
        }.isFailure)
        assertEquals(1, AuditStore(compose.activity).readRecovering().discardedSessionCount)
        val otherTree = requireNotNull(StorageAuditorTrees.getTree("maswe-0002"))
        archive.persistDraft(archive.records!!.single { it.id == id }, otherTree.id, otherTree.startNode, AnnotationEntry("Other draft"))
        compose.waitUntil(15000) { !archive.uiState.value.answerDraftWritePending }
        val savedDrafts = AuditStore(compose.activity).readAnswerDrafts()
        assertTrue("Unrelated draft writes must retain the incompatible draft: $savedDrafts; writer=${draftWriterState(archive)}",
            savedDrafts.contains(incompatibleDraft))
        archive.processIntent(AuditArchiveIntent.ShowNotice(null))
        captureAppContent("S32-incompatible-saved-topic.png")
        click(R.string.back_to_topics)
        compose.waitUntil(10000) { archive.uiState.value.activeTreeId == null }
        click(R.string.export)
        waitFor(label(R.string.export_note_with_drafts))
        click(R.string.cancel)
        compose.onNodeWithContentDescription(label(R.string.more_actions)).performClick()
        click(R.string.record_details)
        click(R.string.delete_audit)
        compose.onNodeWithText(label(R.string.audit_impact, 0, 0, 2), substring = true).assertExists()
        click(R.string.cancel)
        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(null, null))
        compose.waitForIdle()
        compose.onNodeWithText("Updated compatibility review").assertExists()
        val updated = archive.records!!.single { it.target == "Updated compatibility review" }
        assertEquals(id, updated.id)
        archive.delete(updated.id) { }
        compose.waitUntil(15000) { !archive.busy && archive.records?.isEmpty() == true }
        assertTrue(AuditStore(compose.activity).readRecovering().records.isEmpty())
        assertFalse(AuditStore(compose.activity).readAnswerDrafts().any { it.auditId == id })
    }

    @Test fun findingNeedsEvidenceNoteBeforeItCanBeSaved() {
        val target = "Aster Identity Android"
        startAudit(target)
        clickText(label(R.string.audit_starttopic) + " · MASWE-0001")
        click(R.string.scope_yes)
        click(R.string.save_and_continue)
        waitFor(label(R.string.m1_c1_question))
        chooseFindingAndOpenSeverity()
        click(R.string.severity_high)
        waitFor(label(R.string.note_required_for_decision))
        compose.onNodeWithText(label(R.string.save_and_continue)).assertIsNotEnabled()
        val record = AuditStore(compose.activity).read().single { it.target == target }
        assertEquals(0, record.summary().resolved)
        captureAppContent("S41-finding-note-required.png")
    }

    @Test fun changingScopeWarnsBeforeRemovingLaterAnswers() {
        val target = "Northstar Retail Android"
        startAudit(target)
        clickText(label(R.string.audit_starttopic) + " · MASWE-0001")
        click(R.string.scope_yes)
        click(R.string.save_and_continue)
        for (step in 1..4) {
            waitFor(label(when (step) {
                1 -> R.string.m1_c1_question
                2 -> R.string.m1_c2_question
                3 -> R.string.m1_c3_question
                else -> R.string.m1_c4_question
            }))
            click(R.string.unsure)
            click(R.string.save_and_continue)
        }
        waitFor(label(R.string.warning_detail))
        val edit = compose.onAllNodes(hasText(label(R.string.edit_answer)) and hasClickAction()).onFirst()
        edit.performScrollTo().performClick()
        waitFor(label(R.string.m1_scope))
        click(R.string.scope_no)
        compose.onNode(hasSetTextAction()).performTextInput("Bu uygulama sürümünde kapsam dışı.")
        hideKeyboard()
        compose.onNodeWithText(label(R.string.save_and_continue)).assertIsEnabled()
        click(R.string.save_and_continue)
        waitFor(label(R.string.branch_change_prompt, "MASWE-0001", 4))
        compose.onNodeWithText(label(R.string.audit_remove_later)).assertIsDisplayed()
        compose.onNodeWithText(label(R.string.audit_change_scope)).assertIsEnabled()
        captureDialogContent("S33-scope-change-warning.png")
        val record = AuditStore(compose.activity).read().single { it.target == target }
        val before = record.sessions.getValue("maswe-0001")
        assertEquals(6, before.path.size)
        compose.onNodeWithText(label(R.string.cancel)).performClick()
        assertEquals(before, AuditStore(compose.activity).read().single { it.target == target }.sessions.getValue("maswe-0001"))
        val model = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        model.store.beforeArchiveWrite = { error("scope write") }
        click(R.string.save_and_continue)
        click(R.string.audit_change_scope)
        compose.waitUntil(10000) { model.uiState.value.error != null }
        captureAppContent("S85-scope-write-failure.png")
        assertEquals(before, model.records!!.single().sessions.getValue("maswe-0001"))
        model.store.beforeArchiveWrite = null
        click(R.string.retry_save)
        click(R.string.audit_change_scope)
        compose.waitUntil(10000) { model.records!!.single().sessions.getValue("maswe-0001").path.size == 2 }
    }

    @Test fun answerCommitShowsProgressAndPreventsDuplicateAdvance() {
        val target = "Atlas Payments Android"
        startAudit(target)
        clickText(label(R.string.audit_starttopic) + " · MASWE-0001")
        click(R.string.scope_yes)
        click(R.string.save_and_continue)
        waitFor(label(R.string.m1_c1_question))
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        val writeStarted = CountDownLatch(1)
        val releaseWrite = CountDownLatch(1)
        archive.store.beforeArchiveWrite = {
            writeStarted.countDown()
            check(releaseWrite.await(8, TimeUnit.SECONDS)) { "test did not release answer commit" }
        }
        try {
            click(R.string.unsure)
            click(R.string.save_and_continue)
            assertTrue("answer write did not start", writeStarted.await(5, TimeUnit.SECONDS))
            compose.waitUntil(5000) { archive.busy && archive.uiState.value.progressMessage == R.string.saving_audit }
            compose.onNodeWithText(label(R.string.saving_audit)).assertExists()
            compose.onNodeWithText(label(R.string.save_and_continue)).assertIsNotEnabled()
            assertEquals(0, AuditStore(compose.activity).read().single { it.target == target }.summary().resolved)
            captureAppContent("S48-answer-saving.png")
        } finally {
            releaseWrite.countDown()
            archive.store.beforeArchiveWrite = null
        }
        waitFor(label(R.string.m1_c2_question))
        assertEquals(0, AuditStore(compose.activity).read().single { it.target == target }.summary().resolved)
    }

    @Test fun uncertainControlIsRecordedAsMissingEvidence() {
        val target = "Aster Identity Android"
        startAudit(target)
        clickText(label(R.string.audit_starttopic) + " · MASWE-0001")
        click(R.string.scope_yes)
        click(R.string.save_and_continue)
        waitFor(label(R.string.m1_c1_question))
        click(R.string.unsure)
        compose.onNode(
            hasText(label(R.string.unsure), substring = true) and isSelected() and
                SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.RadioButton)
        ).assertExists()
        compose.onNodeWithText(label(R.string.save_and_continue)).assertIsEnabled()
        captureAppContent("S54-uncertain-control-selected.png")
        click(R.string.save_and_continue)
        waitFor(label(R.string.m1_c2_question))
        val summary = AuditStore(compose.activity).read().single { it.target == target }.summary()
        assertEquals(0, summary.resolved)
        assertEquals(1, summary.counts["warning"])
    }

    @Test fun attachmentAloneCanSupportPositiveControl() {
        val target = "Northstar Wallet Android"
        startAudit(target)
        clickText(label(R.string.audit_starttopic) + " · MASWE-0001")
        click(R.string.scope_yes)
        click(R.string.save_and_continue)
        waitFor(label(R.string.m1_c1_question))
        click(R.string.yes)
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        val id = requireNotNull(archive.uiState.value.activeAuditId)
        val attachmentBytes = "MASWE-TEST-ATTACHMENT".toByteArray()
        val evidence = File(compose.activity.cacheDir, "${UUID.randomUUID()}.txt").apply { writeBytes(attachmentBytes) }
        archive.attach(Uri.fromFile(evidence), id, "maswe-0001", "q2")
        compose.waitUntil(15000) { !archive.busy && archive.draft.attachment.isNotEmpty() && archive.draft.sha256.length == 64 }
        compose.onNodeWithText(label(R.string.save_and_continue)).assertIsEnabled()
        click(R.string.remove)
        compose.waitUntil(10000) { archive.draft.attachment.isEmpty() && archive.draft.sha256.isEmpty() }
        assertEquals(R.string.evidence_removed, archive.uiState.value.notice)
        captureAppContent("S50-evidence-removed.png")
        archive.attach(Uri.fromFile(evidence), id, "maswe-0001", "q2")
        compose.waitUntil(15000) { !archive.busy && archive.draft.attachment.isNotEmpty() && archive.draft.sha256.length == 64 }
        captureAppContent("S55-positive-control-with-attachment.png")
        click(R.string.save_and_continue)
        waitFor(label(R.string.m1_c2_question))
        val saved = AuditStore(compose.activity).read().single { it.target == target }.sessions.getValue("maswe-0001")
        assertEquals("q3", saved.path.last())
        assertEquals(64, saved.annotations.getValue("q2").sha256.length)
        assertArrayEquals(attachmentBytes, Base64.getDecoder().decode(saved.annotations.getValue("q2").attachment))
    }

    @Test fun severityPickerCanBeCancelledWithoutChangingSavedDecision() {
        val target = "Aster Wallet Android"
        startAudit(target)
        clickText(label(R.string.audit_starttopic) + " · MASWE-0001")
        click(R.string.scope_yes)
        click(R.string.save_and_continue)
        waitFor(label(R.string.m1_c1_question))
        hideKeyboard()
        compose.onNode(
            hasText(label(R.string.no)) and hasClickAction() and
                SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.RadioButton)
        ).performScrollTo().performClick()
        waitFor(label(R.string.severity_picker_title))
        compose.onNode(hasText(label(R.string.severity_picker_title)) and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading), useUnmergedTree = true).assertExists()
        for (level in listOf(R.string.severity_low, R.string.severity_medium, R.string.severity_high, R.string.severity_critical)) {
            compose.onNodeWithText(label(level)).assertExists()
        }
        captureDialogContent("S56-severity-picker.png")
        compose.onNodeWithText(label(R.string.cancel)).performClick()
        compose.onAllNodes(isDialog()).assertCountEquals(0)
        compose.onNodeWithText(label(R.string.severity_selection_cancelled)).assertExists()
        val record = AuditStore(compose.activity).read().single { it.target == target }
        assertTrue(record.sessions.getValue("maswe-0001").annotations.containsKey("q1"))
        assertFalse(record.sessions.getValue("maswe-0001").annotations.containsKey("q2"))
        captureAppContent("S57-severity-picker-cancelled.png")
    }

    @Test fun completedPositiveChecklistShowsVerifiedResult() {
        val target = "Aster Identity Android"
        startAudit(target)
        clickText(label(R.string.audit_starttopic) + " · MASWE-0001")
        click(R.string.scope_yes)
        click(R.string.save_and_continue)
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        val auditId = requireNotNull(archive.uiState.value.activeAuditId)
        for (step in 1..4) {
            waitFor(label(when (step) {
                1 -> R.string.m1_c1_question
                2 -> R.string.m1_c2_question
                3 -> R.string.m1_c3_question
                else -> R.string.m1_c4_question
            }))
            if (step == 1) {
                val evidence = File(compose.activity.cacheDir, "${UUID.randomUUID()}.txt").apply { writeText("Verified evidence") }
                archive.attach(Uri.fromFile(evidence), auditId, "maswe-0001", "q2")
                compose.waitUntil(15000) { !archive.busy && archive.draft.attachment.isNotEmpty() }
            } else {
                compose.onNode(hasSetTextAction()).performTextInput("EV-VERIFIED-$step")
                hideKeyboard()
            }
            click(R.string.yes)
            click(R.string.save_and_continue)
        }
        waitFor(label(R.string.pass_detail))
        val record = AuditStore(compose.activity).read().single { it.target == target }
        assertEquals(1, record.summary().resolved)
        assertEquals(4, record.summary().counts["pass"])
        captureAppContent("S59-verified-result.png")
        click(R.string.save_file)
        waitFor(label(R.string.file_warning))
        captureDialogContent("S62-evidence-copy-confirmation.png")
        click(R.string.cancel)
        waitFor(label(R.string.pass_detail))
        assertEquals(1, AuditStore(compose.activity).read().single { it.target == target }.summary().resolved)
        val savedEntry = record.sessions.getValue("maswe-0001").annotations.getValue("q2")
        archive.prepareAttachment(savedEntry)
        archive.export(Uri.parse("content://missing-copy-provider/document/1"), report = false)
        compose.waitUntil(15000) { !archive.busy && archive.uiState.value.error == R.string.file_error }
        compose.onNodeWithText(label(R.string.file_error)).assertExists()
        compose.onNodeWithText(label(R.string.retry_save)).assertExists()
        compose.onNodeWithText(label(R.string.file_warning)).assertExists()
        assertEquals(savedEntry.attachment, AuditStore(compose.activity).read().single { it.target == target }
            .sessions.getValue("maswe-0001").annotations.getValue("q2").attachment)
        captureDialogContent("S64-evidence-copy-error.png")
        click(R.string.retry_save)
        compose.waitUntil(15000) { !archive.busy && archive.uiState.value.error == R.string.file_error }
        click(R.string.cancel)
        assertNull(archive.uiState.value.error)
        val copiedFile = File(compose.activity.cacheDir, "${UUID.randomUUID()}.bin")
        archive.prepareAttachment(savedEntry)
        archive.export(Uri.fromFile(copiedFile), report = false)
        compose.waitUntil(15000) { !archive.busy && archive.uiState.value.notice == R.string.file_ok }
        assertArrayEquals(Base64.getDecoder().decode(savedEntry.attachment), copiedFile.readBytes())
        captureAppContent("S65-evidence-copy-success.png")
    }

    @Test fun incompleteChecklistShowsWarningResultAndOpenCount() {
        val target = "Atlas Payments Android"
        startAudit(target)
        clickText(label(R.string.audit_starttopic) + " · MASWE-0001")
        click(R.string.scope_yes)
        click(R.string.save_and_continue)
        for (step in 1..4) {
            waitFor(label(when (step) {
                1 -> R.string.m1_c1_question
                2 -> R.string.m1_c2_question
                3 -> R.string.m1_c3_question
                else -> R.string.m1_c4_question
            }))
            click(R.string.unsure)
            click(R.string.save_and_continue)
        }
        waitFor(label(R.string.warning_detail))
        val record = AuditStore(compose.activity).read().single { it.target == target }
        assertEquals(0, record.summary().resolved)
        assertEquals(4, record.summary().counts["warning"])
        captureAppContent("S60-warning-result-open.png")
    }

    @Test fun dashboardStatusCountersUseFourColumnsAtReferencePhoneWidth() {
        startAudit("Counter-layout-" + UUID.randomUUID().toString().take(6))
        val progress = compose.onNodeWithContentDescription(label(R.string.progress_accessibility, 0, 6))
            .fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(0f, progress.current, 0f)
        assertEquals(0f..6f, progress.range)
        compose.onNodeWithText(label(R.string.domain_storage)).assertExists()
        compose.onNodeWithText("MASVS-STORAGE").assertExists()
        compose.onNodeWithText(label(R.string.catalog_counts, 8, 78)).assertExists()
        val pass = compose.onNodeWithText(label(R.string.pass)).fetchSemanticsNode().boundsInRoot
        val fail = compose.onNodeWithText(label(R.string.fail)).fetchSemanticsNode().boundsInRoot
        val warning = compose.onNodeWithText(label(R.string.warning)).fetchSemanticsNode().boundsInRoot
        val info = compose.onNodeWithText(label(R.string.info)).fetchSemanticsNode().boundsInRoot
        assertEquals(pass.center.y, fail.center.y, 1f)
        assertEquals(pass.center.y, warning.center.y, 1f)
        assertEquals(pass.center.y, info.center.y, 1f)
        assertTrue("Pass counter should be left of fail counter", pass.center.x < fail.center.x)
        assertTrue("Finding counter should be left of missing-evidence counter", fail.center.x < warning.center.x)
        assertTrue("Missing-evidence counter should be left of out-of-scope counter", warning.center.x < info.center.x)
    }

    @Test fun dashboardStatusCountersAdaptToPhoneWidth() {
        startAudit("Narrow-counter-" + UUID.randomUUID().toString().take(6))
        val pass = compose.onNodeWithText(label(R.string.pass)).fetchSemanticsNode().boundsInRoot
        val fail = compose.onNodeWithText(label(R.string.fail)).fetchSemanticsNode().boundsInRoot
        val warning = compose.onNodeWithText(label(R.string.warning)).fetchSemanticsNode().boundsInRoot
        val info = compose.onNodeWithText(label(R.string.info)).fetchSemanticsNode().boundsInRoot
        assertEquals(pass.center.y, fail.center.y, 1f)
        assertEquals(warning.center.y, info.center.y, 1f)
        assertTrue("Pass and fail counters should occupy the first row", pass.center.x < fail.center.x)
        assertTrue("Warning and info counters should be ordered left to right", warning.center.x < info.center.x)
        val compact = compose.activity.resources.configuration.screenWidthDp < 332
        if (compact) {
            assertTrue("Second counter row should be below the first", warning.center.y > pass.center.y)
        } else {
            assertEquals("Reference width should keep all counters in one row", pass.center.y, warning.center.y, 1f)
        }
    }

    @Test fun dashboardContentStaysCenteredAndReadableOnWideViewport() {
        startAudit("Wide-layout-" + UUID.randomUUID().toString().take(6))
        val density = compose.activity.resources.displayMetrics.density
        val viewport = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val domain = compose.onNode(hasClickAction() and hasText("MASVS-STORAGE"))
            .fetchSemanticsNode().boundsInRoot
        val viewportDp = viewport.width / density
        val domainWidthDp = domain.width / density
        val leftInsetDp = domain.left / density
        val rightInsetDp = (viewport.right - domain.right) / density

        val expectedWideContentDp = 720f - 2f * 18f
        assertTrue("Domain row must fit within the 720 dp container after 18 dp gutters: $domainWidthDp",
            domainWidthDp <= expectedWideContentDp + 0.5f)
        assertTrue("Content must remain centered: left=$leftInsetDp dp right=$rightInsetDp dp",
            kotlin.math.abs(leftInsetDp - rightInsetDp) <= 1.5f)
        if (viewportDp >= 756f) {
            assertEquals("Wide content should use the 720 dp container minus its gutters",
                expectedWideContentDp, domainWidthDp, 1f)
        }
    }

    @Test fun captureActiveDashboardReferenceState() {
        val localeManager = compose.activity.getSystemService(LocaleManager::class.java)
        val originalLocales = localeManager.applicationLocales
        localeManager.applicationLocales = LocaleList.forLanguageTags("tr-TR")
        compose.activityRule.scenario.recreate()
        try {
            val model = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
            val record = AuditRecord(
                id = "visual-s14-reference",
                target = "Atlas Mobile Android 15",
                reviewer = "Ece Kaya",
                createdAt = 1_798_709_800_000,
            )
            model.store.write(listOf(record))
            model.reload()
            compose.waitUntil(15000) { !model.busy && model.records?.any { it.id == record.id } == true }
            waitFor(record.target)
            compose.waitForIdle()
            captureAppContent("S01-archive-with-record.png")
            model.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(record.id, null))
            waitFor(label(R.string.dashboard))
            compose.waitForIdle()
            captureAppContent("S14-active-dashboard.png")

            model.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveCategory("masvs_storage"))
            waitFor(label(R.string.domain_storage))
            waitFor("MASWE-0001")
            compose.onNodeWithContentDescription(label(R.string.category_progress, 0, 6, 6), substring = true).assertExists()
            compose.onNodeWithText(label(R.string.search_results_count, 6)).assertDoesNotExist()
            compose.onNodeWithText(label(R.string.m1_title)).assertExists()
            compose.onNodeWithText("Sensitive Data Stored Unencrypted in Private Storage").assertDoesNotExist()
            compose.waitForIdle()
            captureAppContent("S21-storage-topics.png")

            model.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveCategory(null))
            model.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetSearchOpen(true))
            waitFor(label(R.string.search_topics))
            waitFor(label(R.string.m1_title))
            compose.onNodeWithText("Sensitive Data Stored Unencrypted in Private Storage").assertDoesNotExist()
            compose.waitForIdle()
            captureAppContent("S26-global-search.png")

            model.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetSearchOpen(false))
            model.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveCategory("masvs_crypto"))
            waitFor(label(R.string.domain_crypto))
            waitFor("MASWE-0007")
            compose.onNodeWithText(label(R.string.topic_0007_title)).assertExists()
            val topicCodeBounds = compose.onNodeWithText("MASWE-0007", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            val plannedBounds = compose.onAllNodesWithContentDescription(
                label(R.string.planned_topic_status), useUnmergedTree = true,
            ).onFirst().fetchSemanticsNode().boundsInRoot
            assertTrue("Planned status must share the topic code row",
                plannedBounds.top < topicCodeBounds.bottom && plannedBounds.bottom > topicCodeBounds.top)
            compose.waitForIdle()
            captureAppContent("S22-planned-category.png")

            model.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetCategoryTopicFilter("findings"))
            waitFor(label(R.string.no_topics_found))
            compose.onNode(hasText(label(R.string.no_topics_found)) and
                SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading), useUnmergedTree = true).assertExists()
            compose.onNodeWithText(label(R.string.clear_filter)).assertExists()
            compose.waitForIdle()
            captureAppContent("S23-empty-category-filter.png")
            model.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetCategoryTopicFilter("all"))
            waitFor("MASWE-0007")

            model.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveCategory(null))
            model.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetSearchOpen(true))
            model.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetDashboardQuery("MASWE-0078"))
            waitFor("MASWE-0078")
            compose.onNodeWithText("MASWE-0001").assertDoesNotExist()
            compose.waitForIdle()
            captureAppContent("S27-code-search.png")

            model.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetDashboardQuery("no-such-topic-xyz"))
            waitFor(label(R.string.no_topics_found))
            compose.onNode(hasText(label(R.string.no_topics_found)) and
                SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading), useUnmergedTree = true).assertExists()
            compose.onNodeWithText(label(R.string.clear_filter)).assertExists()
            compose.waitForIdle()
            captureAppContent("S28-search-no-results.png")
        } finally {
            localeManager.applicationLocales = originalLocales
        }
    }

    @Test fun archiveLimitRejectsOneByteOverAndPreservesPriorArchive() {
        val context = compose.activity
        val dir = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
        val isolated = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir() = dir
        }
        try {
            val store = AuditStore(isolated)
            val template = AuditRecord(
                id = "limit-test",
                target = "LIMIT-TEST",
                reviewer = "Reviewer",
                createdAt = 1,
                sessions = mapOf("maswe-0001" to StoredSession(
                    path = listOf("q1", "q2"),
                    updatedAt = 2,
                    annotations = mapOf("q1" to AnnotationEntry(note = "")),
                )),
            )
            val limit = 8 * 1024 * 1024
            val fixedBytes = Json.encodeToString(listOf(template)).toByteArray().size
            val acceptedNote = "x".repeat(limit - fixedBytes)
            val accepted = template.copy(sessions = mapOf("maswe-0001" to StoredSession(
                path = listOf("q1", "q2"),
                updatedAt = 2,
                annotations = mapOf("q1" to AnnotationEntry(note = acceptedNote)),
            )))
            assertEquals(limit, Json.encodeToString(listOf(accepted)).toByteArray().size)
            store.write(listOf(accepted))
            assertEquals(accepted, store.read().single())

            val rejected = accepted.copy(sessions = mapOf("maswe-0001" to StoredSession(
                path = listOf("q1", "q2"),
                updatedAt = 3,
                annotations = mapOf("q1" to AnnotationEntry(note = acceptedNote + "x")),
            )))
            assertTrue(runCatching { store.write(listOf(rejected)) }.exceptionOrNull() is ArchiveFull)
            assertEquals(accepted, store.read().single())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun archiveEnospcPreservesAtomicBackupAndCanRetry() {
        val context = compose.activity
        val dir = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
        val isolated = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir() = dir
        }
        try {
            val store = AuditStore(isolated)
            val original = AuditRecord(
                id = "enospc-test",
                target = "ORIGINAL-ARCHIVE",
                reviewer = "Reviewer",
                createdAt = 1,
            )
            val replacement = original.copy(target = "RETRIED-ARCHIVE")
            store.write(listOf(original))

            store.beforeArchivePayloadWrite = {
                throw java.io.IOException("write failed: ENOSPC (No space left on device)")
            }
            val failure = runCatching { store.write(listOf(replacement)) }.exceptionOrNull()
            store.beforeArchivePayloadWrite = null

            assertTrue("Expected a kernel no-space write failure: $failure",
                failure is java.io.IOException &&
                    (failure.message.orEmpty().contains("ENOSPC") || failure.message.orEmpty().contains("No space left on device")))
            assertEquals("AtomicFile must restore the previous archive after ENOSPC", listOf(original), store.read())

            store.write(listOf(replacement))
            assertEquals(listOf(replacement), store.read())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun answerDraftWriteFailureKeepsLatestNoteAndRetryPersistsIt() {
        val context = compose.activity
        val dir = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
        val isolated = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir() = dir
        }
        try {
            val store = AuditStore(isolated)
            val record = AuditRecord("retry-${UUID.randomUUID()}", "RETRY-TEST", "Reviewer", 1)
            store.write(listOf(record))
            var failDraftWrites = true
            store.beforeAnswerDraftWrite = { check(!failDraftWrites) { "injected draft write failure" } }
            val model = ArchiveViewModel(context.application, store)
            compose.waitUntil(15000) { !model.busy && model.records?.any { it.id == record.id } == true }

            val latest = AnnotationEntry(note = "LATEST-NOTE-MUST-SURVIVE")
            model.persistDraft(record, "maswe-0001", "q1", latest)
            compose.waitUntil(15000) { model.uiState.value.draftWriteFailed }
            assertEquals(latest.note, model.uiState.value.answerDrafts.single().entry.note)

            failDraftWrites = false
            model.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.RetryPendingDrafts)
            compose.waitUntil(15000) {
                !model.uiState.value.answerDraftWritePending && !model.uiState.value.draftWriteFailed
            }
            val stored = store.readAnswerDrafts().single { it.auditId == record.id }
            assertEquals(latest.note, stored.entry.note)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun failedAnswerSaveStaysInlineAndRetriesSameDecision() {
        val model = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        val store = model.store
        val record = AuditRecord(
            "inline-retry-${UUID.randomUUID()}", "INLINE-RETRY", "Reviewer", 1,
            sessions = mapOf("maswe-0001" to StoredSession(
                listOf("q1", "q2"), 2, mapOf("q1" to AnnotationEntry(note = "In scope")),
            )),
        )
        store.write(listOf(record))
        model.reload()
        compose.waitUntil(15000) { !model.busy && model.records?.any { it.id == record.id } == true }
        var failWrites = true
        store.beforeArchiveWrite = { check(!failWrites) { "injected answer commit failure" } }
        try {
            compose.waitUntil(15000) { !model.busy && model.records?.any { it.id == record.id } == true }
            model.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.SetActiveLocation(record.id, "maswe-0001"))
            waitFor(label(R.string.m1_c1_question))
            compose.onNode(hasSetTextAction()).performTextInput("Preserved answer after write error")
            click(R.string.yes)
            compose.waitUntil(10000) {
                model.uiState.value.draft.note == "Preserved answer after write error" &&
                    model.uiState.value.draftChoiceText == "yes"
            }
            compose.onNodeWithText(label(R.string.save_and_continue)).assertIsEnabled().performClick()
            try {
                compose.waitUntil(15000) { model.uiState.value.inlineError && model.uiState.value.error == R.string.save_error }
            } catch (error: Throwable) {
                throw AssertionError(
                    "Inline save error did not arrive; state=${model.uiState.value}; draft=${model.draft}",
                    error,
                )
            }
            val saveError = compose.onNodeWithText(label(R.string.save_error)).assertIsDisplayed().fetchSemanticsNode()
            val liveRegion = if (SemanticsProperties.LiveRegion in saveError.config) {
                saveError.config[SemanticsProperties.LiveRegion]
            } else null
            assertEquals(LiveRegionMode.Assertive, liveRegion)
            compose.onNodeWithText(label(R.string.retry_save)).assertIsDisplayed().assertIsEnabled()
            compose.onAllNodes(isDialog()).assertCountEquals(0)
            assertEquals("Preserved answer after write error", model.uiState.value.draft.note)
            assertEquals("yes", model.uiState.value.draftChoiceText)
            captureAppContent("S39-inline-answer-save-error.png")

            failWrites = false
            click(R.string.retry_save)
            waitFor(label(R.string.m1_c2_question))
            val saved = store.read().single().sessions.getValue("maswe-0001")
            assertEquals("q3", saved.path.last())
            assertEquals("Preserved answer after write error", saved.annotations.getValue("q2").note)
        } finally {
            store.beforeArchiveWrite = null
        }
    }

    @Test fun newerAnswerDraftWinsWhenAnOlderWriteIsStillInFlight() {
        val context = compose.activity
        val dir = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
        val isolated = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir() = dir
        }
        val writeStarted = CountDownLatch(1)
        val releaseWrite = CountDownLatch(1)
        val blockFirstWrite = AtomicBoolean(true)
        try {
            val store = AuditStore(isolated)
            val record = AuditRecord("race-${UUID.randomUUID()}", "RACE-TEST", "Reviewer", 1)
            store.write(listOf(record))
            store.beforeAnswerDraftWrite = {
                if (blockFirstWrite.compareAndSet(true, false)) {
                    writeStarted.countDown()
                    check(releaseWrite.await(5, TimeUnit.SECONDS)) { "test did not release delayed write" }
                }
            }
            val model = ArchiveViewModel(context.application, store)
            compose.waitUntil(15000) { !model.busy && model.records?.any { it.id == record.id } == true }
            model.persistDraft(record, "maswe-0001", "q1", AnnotationEntry(note = "OLDER-SNAPSHOT"))
            assertTrue("first write never entered", writeStarted.await(5, TimeUnit.SECONDS))
            model.persistDraft(record, "maswe-0001", "q1", AnnotationEntry(note = "NEWEST-SNAPSHOT"))
            releaseWrite.countDown()
            compose.waitUntil(15000) {
                !model.uiState.value.answerDraftWritePending &&
                    store.readAnswerDrafts().any { it.auditId == record.id && it.entry.note == "NEWEST-SNAPSHOT" }
            }
            assertEquals("NEWEST-SNAPSHOT", store.readAnswerDrafts().single { it.auditId == record.id }.entry.note)
        } finally {
            releaseWrite.countDown()
            dir.deleteRecursively()
        }
    }

    @Test fun clearingDraftWhileAnOlderWriteIsInFlightDoesNotResurrectIt() {
        val context = compose.activity
        val dir = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
        val isolated = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir() = dir
        }
        val writeStarted = CountDownLatch(1)
        val releaseWrite = CountDownLatch(1)
        val blockFirstWrite = AtomicBoolean(true)
        try {
            val store = AuditStore(isolated)
            val record = AuditRecord("clear-race-${UUID.randomUUID()}", "CLEAR-RACE-TEST", "Reviewer", 1)
            store.write(listOf(record))
            store.beforeAnswerDraftWrite = {
                if (blockFirstWrite.compareAndSet(true, false)) {
                    writeStarted.countDown()
                    check(releaseWrite.await(5, TimeUnit.SECONDS)) { "test did not release delayed write" }
                }
            }
            val model = ArchiveViewModel(context.application, store)
            compose.waitUntil(15000) { !model.busy && model.records?.any { it.id == record.id } == true }
            model.persistDraft(record, "maswe-0001", "q1", AnnotationEntry(note = "MUST-BE-CLEARED"))
            assertTrue("first write never entered", writeStarted.await(5, TimeUnit.SECONDS))
            model.discardPendingDrafts(record.id, "maswe-0001", "q1")
            releaseWrite.countDown()
            compose.waitUntil(15000) {
                !model.uiState.value.answerDraftWritePending && store.readAnswerDrafts().none { it.auditId == record.id }
            }
            assertTrue(store.readAnswerDrafts().none { it.auditId == record.id })
        } finally {
            releaseWrite.countDown()
            dir.deleteRecursively()
        }
    }

    @Test fun attachmentLimitAcceptsOneMibAndRejectsOneByteMoreWithoutReplacingIt() {
        val target = "Attachment-" + UUID.randomUUID().toString().take(6)
        startAudit(target)
        clickText(label(R.string.audit_starttopic) + " · MASWE-0001")
        click(R.string.scope_yes)
        click(R.string.save_and_continue)
        waitFor(label(R.string.m1_c1_question))
        compose.onNode(hasSetTextAction()).performTextInput("Kanıt eklenince bu not korunur.")
        val archive = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        compose.waitUntil(15000) { !archive.uiState.value.answerDraftWritePending }
        val auditId = requireNotNull(archive.uiState.value.activeAuditId)
        val exactBytes = ByteArray(1024 * 1024) { (it % 251).toByte() }
        val exact = File(compose.activity.cacheDir, "${UUID.randomUUID()}.bin").apply { writeBytes(exactBytes) }
        archive.attach(Uri.fromFile(exact), auditId, "maswe-0001", "q2")
        compose.waitUntil(15000) {
            !archive.busy && archive.draft.attachment.isNotEmpty() && archive.draft.sha256.length == 64
        }
        val accepted = archive.draft
        assertEquals("Kanıt eklenince bu not korunur.", accepted.note)
        assertArrayEquals(exactBytes, Base64.getDecoder().decode(accepted.attachment))
        compose.waitUntil(15000) { archive.uiState.value.notice == R.string.evidence_attached }
        compose.waitUntil(15000) { !archive.uiState.value.answerDraftWritePending }
        compose.waitForIdle()
        captureAppContent("S37-evidence-attached.png")

        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearError)
        archive.attach(Uri.parse("content://expired.permission.provider/document/1"), auditId, "maswe-0001", "q2")
        compose.waitUntil(15000) { !archive.busy && archive.uiState.value.error != null }
        assertEquals(accepted.sha256, archive.draft.sha256)
        assertEquals(accepted.attachment, archive.draft.attachment)

        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearError)
        val empty = File(compose.activity.cacheDir, "${UUID.randomUUID()}.empty").apply { writeBytes(byteArrayOf()) }
        archive.attach(Uri.fromFile(empty), auditId, "maswe-0001", "q2")
        compose.waitUntil(15000) { !archive.busy && archive.uiState.value.error != null }
        assertEquals(accepted.sha256, archive.draft.sha256)
        assertEquals(accepted.attachment, archive.draft.attachment)

        archive.processIntent(com.hasantuncay.mobsec.auditor.contract.AuditArchiveIntent.ClearError)
        val oversized = File(compose.activity.cacheDir, "${UUID.randomUUID()}.bin").apply {
            writeBytes(ByteArray(1024 * 1024 + 1) { (it % 251).toByte() })
        }
        archive.attach(Uri.fromFile(oversized), auditId, "maswe-0001", "q2")
        compose.waitUntil(15000) { !archive.busy && archive.uiState.value.error != null }
        assertEquals(accepted.sha256, archive.draft.sha256)
        assertEquals(accepted.attachment, archive.draft.attachment)
        assertEquals("evidence_error", compose.activity.resources.getResourceEntryName(archive.uiState.value.error!!))
        assertTrue(archive.uiState.value.inlineError)
        compose.onNodeWithText(label(R.string.evidence_error)).assertExists()
        compose.waitForIdle()
        captureAppContent("S38-invalid-evidence.png")
    }

    @Test fun revokedEvidenceReadPermissionReportsErrorAndPreservesExistingDraft() {
        val model = ArchiveViewModel(
            compose.activity.application,
            attachmentStreamOverride = { throw SecurityException("document permission revoked") },
        )
        compose.waitUntil(15000) { model.records != null && !model.busy }
        val previous = AnnotationEntry("Keep this note", "high", "a".repeat(64), Base64.getEncoder().encodeToString("existing".toByteArray()))
        model.draft = previous

        model.attach(Uri.parse("content://revoked/document"), "audit", "maswe-0001", "q1")
        compose.waitUntil(15000) { !model.busy && model.uiState.value.error == R.string.evidence_error }

        assertEquals(previous, model.draft)
        assertEquals(R.string.evidence_error, model.uiState.value.error)
    }

    @Test fun recordDetailsDateFollowsSelectedLanguage() {
        val timestamp = 1797595200000L
        val model = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        model.store.write(listOf(AuditRecord("localized-date", "Date sample", "Reviewer", timestamp)))
        model.reload()
        waitFor("Date sample")
        clickText("Date sample")
        compose.onNodeWithContentDescription(label(R.string.more_actions)).performClick()
        click(R.string.record_details)
        waitFor(auditRecordDateTime(timestamp, java.util.Locale.forLanguageTag("tr-TR")))
        click(R.string.close)
        clickText("TR")
        clickText("English")
        compose.waitUntil(10000) { compose.activity.resources.configuration.locales[0].language == "en" }
        compose.onNodeWithContentDescription(label(R.string.more_actions)).performClick()
        click(R.string.record_details)
        waitFor(auditRecordDateTime(timestamp, java.util.Locale.ENGLISH))
        captureDialogContent("date-details-en.png")
    }

    @Test fun languageAndCreateFailurePreserveBothFields() {
        val model = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        val sample = AuditRecord("archive-language", "Atlas Mobil · 4.8.2 · Pixel 9 Pro", "Ece Kaya", 1797595200000,
            mapOf("maswe-0001" to fixtureSession(1,"scope_yes","yes","yes","yes","yes"),
                "maswe-0002" to fixtureSession(2,"scope_yes","yes","no","yes"),
                "maswe-0004" to fixtureSession(4,"scope_no")))
        model.store.write(listOf(sample))
        model.reload()
        waitFor("Atlas Mobil")
        clickText("TR")
        compose.onNodeWithText("Türkçe").assertIsSelected()
        captureDialogContent("S92-archive-language.png")
        click(R.string.cancel)
        click(R.string.new_audit)
        waitForCreateForm()
        model.store.beforeCreateDraftWrite = { error("draft write") }
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextInput("Atlas Mobil · 4.8.2 · Pixel 9 Pro")
        fields[1].performTextInput("Ece Kaya")
        hideKeyboard()
        clickText("TR")
        clickText("English")
        waitFor("New audit")
        fields[0].assertTextContains("Atlas Mobil · 4.8.2 · Pixel 9 Pro")
        fields[1].assertTextContains("Ece Kaya")
        compose.waitUntil(10000) { model.uiState.value.createDraftWriteFailed }
        compose.onNodeWithText(label(R.string.draft_saved)).assertDoesNotExist()
        captureAppContent("language-en.png")
        clickText("EN")
        clickText("Türkçe")
        waitFor("Yeni denetim")
        compose.waitUntil(10000) { model.uiState.value.createDraftWriteFailed }
        click(R.string.cancel)
        captureDialogContent("S81-form-write-failure.png")
        model.store.beforeCreateDraftWrite = null
        click(R.string.retry)
        compose.waitUntil(10000) { !model.uiState.value.createDraftWriteFailed && !model.uiState.value.createDraftWritePending }
        click(R.string.keep_draft)
        compose.waitUntil(10000) { !model.uiState.value.createFormOpen }
        assertEquals("Ece Kaya", model.store.readCreateDrafts().single().reviewer)
        assertEquals(1, model.store.readCreateDrafts().size)
    }

    private fun fixtureSession(index: Int, vararg decisions: String): StoredSession {
        val tree = StorageAuditorTrees.allStorageTrees[index - 1]
        val path = mutableListOf(tree.startNode)
        val annotations = mutableMapOf<String, AnnotationEntry>()
        decisions.forEach { choice ->
            val node = tree.nodes.getValue(path.last()) as QuestionNode
            annotations[path.last()] = AnnotationEntry(
                if (choice in listOf("yes","no","scope_no")) "QA" else "",
                severity = if (choice == "no") "severity_high" else "",
            )
            path += node.options.single { it.text == choice }.next
        }
        return StoredSession(path, 1797595200000, annotations)
    }

    @Test fun matchingOverviewAndReviewerIsolation() {
        val model = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        val record = AuditRecord("visual-atlas", "Atlas Mobil · 4.8.2 · Pixel 9 Pro", "Ece Kaya", 1797595200000,
            mapOf(
                "maswe-0001" to fixtureSession(1,"scope_yes","yes","yes","yes","yes"),
                "maswe-0002" to fixtureSession(2,"scope_yes","yes","no","yes"),
                "maswe-0003" to fixtureSession(3,"scope_yes","yes","yes","yes","unsure"),
                "maswe-0004" to fixtureSession(4,"scope_no"),
                "maswe-0005" to fixtureSession(5,"scope_yes"),
            ))
        model.store.write(listOf(record,record.copy(id="other",reviewer="Deniz Erol",sessions=emptyMap())))
        model.reload()
        waitFor("Atlas Mobil")
        captureAppContent("S80-reviewers.png")
        compose.onAllNodesWithText("Atlas Mobil")[0].performClick()
        waitFor("Ece Kaya")
        waitFor(label(R.string.dashboard))
        assertEquals("visual-atlas",model.uiState.value.activeAuditId)
        assertEquals(3,record.summary().resolved)
        captureAppContent("S14-atlas.png")
        model.processIntent(AuditArchiveIntent.SetActiveCategory("masvs_storage"))
        waitFor(label(R.string.m1_title))
        listOf(R.string.pass, R.string.fail, R.string.warning, R.string.info, R.string.partial, R.string.pending).forEach {
            compose.onNodeWithContentDescription(label(it)).assertExists()
        }
        captureAppContent("S21-matching.png")
        model.processIntent(AuditArchiveIntent.SetActiveCategory(null))
        model.processIntent(AuditArchiveIntent.SetSearchOpen(true))
        model.processIntent(AuditArchiveIntent.SetDashboardQuery("0078"))
        model.processIntent(AuditArchiveIntent.SetDashboardTopicFilter("active"))
        waitFor(label(R.string.no_topics_found))
        hideKeyboard()
        captureAppContent("S84-active-empty.png")
        click(R.string.audit_only_active)
        waitFor("MASWE-0078")
        assertEquals("0078",model.uiState.value.dashboardQuery)
    }

    @Test fun pendingProofAndDraftFailuresAreRecoverable() {
        startAudit("Atlas Mobil")
        val model = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        click(R.string.export)
        captureDialogContent("S89-empty-report.png")
        click(R.string.cancel)
        clickText(label(R.string.audit_starttopic) + " · MASWE-0001")
        click(R.string.scope_yes)
        click(R.string.save_and_continue)
        waitFor(label(R.string.m1_c1_question))
        click(R.string.yes)
        compose.onNodeWithText(label(R.string.save_and_continue)).assertIsNotEnabled()
        captureAppContent("S87-required-proof.png")
        model.store.beforeAnswerDraftWrite = { error("draft write") }
        compose.onNode(hasSetTextAction()).performTextInput("Evidence 042")
        hideKeyboard()
        compose.waitUntil(10000) { model.uiState.value.draftWriteFailed }
        compose.onNodeWithContentDescription(label(R.string.back)).performClick()
        waitFor(label(R.string.keep_draft))
        captureDialogContent("S86-review-write-failure.png")
        model.store.beforeAnswerDraftWrite = null
        click(R.string.retry)
        compose.waitUntil(10000) { !model.uiState.value.draftWriteFailed && !model.uiState.value.answerDraftWritePending }
        click(R.string.keep_draft)
        waitFor(label(R.string.dashboard))
        model.processIntent(AuditArchiveIntent.SetActiveCategory("masvs_storage"))
        model.processIntent(AuditArchiveIntent.SetCategoryTopicFilter("drafts"))
        waitFor("MASWE-0001")
        compose.onNodeWithText("MASWE-0002").assertDoesNotExist()
        captureAppContent("S83-draft-filter.png")
        clickText("MASWE-0001")
        waitFor("Evidence 042")
        click(R.string.restart)
        captureDialogContent("S90-reset-with-draft.png")
        click(R.string.cancel)
        model.processIntent(AuditArchiveIntent.SetActiveLocation(model.uiState.value.activeAuditId,null))
        model.processIntent(AuditArchiveIntent.SetActiveCategory(null))
        waitFor(label(R.string.dashboard))
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label(R.string.delete_audit)))
        click(R.string.delete_audit)
        captureDialogContent("S91-delete-with-draft.png")
        click(R.string.cancel)
        assertEquals(1,model.records!!.size)
    }

    @Test fun missingProofReopensExactAnswerAndKeepsFinding() {
        val model = androidx.lifecycle.ViewModelProvider(compose.activity)[ArchiveViewModel::class.java]
        val record = AuditRecord("proof-only", "Atlas Mobil · 4.8.2 · Pixel 9 Pro", "Ece Kaya", 1797595200000,
            (1..6).associate { n ->
                val count = listOf(4,3,4,3,3,4)[n - 1]
                val choices = Array(count) { if (n == 3 && it == 1) "unsure" else "yes" }
                "maswe-000$n" to fixtureSession(n,"scope_yes",*choices)
            })
        model.store.write(listOf(record))
        model.reload()
        waitFor("Atlas Mobil")
        clickText("Atlas Mobil")
        val resume = label(R.string.audit_resumewarning) + " · MASWE-0003"
        waitFor(resume)
        captureAppContent("S82-last-proof.png")
        clickText(resume)
        click(R.string.audit_resumewarning)
        waitFor(label(R.string.m3_c2_question))
        val mixed = record.copy(sessions = record.sessions + ("maswe-0002" to fixtureSession(2,"scope_yes","yes","no","unsure")))
        model.store.write(listOf(mixed))
        model.reload()
        compose.waitUntil(10000) { !model.busy && model.records?.single()?.sessions == mixed.sessions }
        model.processIntent(AuditArchiveIntent.SetActiveLocation(mixed.id, "maswe-0002"))
        waitFor(label(R.string.fail_detail))
        captureAppContent("S88-finding-and-proof.png")
        click(R.string.audit_resumewarning)
        waitFor(label(R.string.m2_c3_question))
        click(R.string.yes)
        compose.onNode(hasSetTextAction()).performTextInput("QA evidence")
        hideKeyboard()
        click(R.string.save_and_continue)
        compose.waitUntil(10000) { model.records?.single()?.summary()?.counts?.get("warning") == 1 }
        assertEquals(1, model.records!!.single().summary().counts["fail"])
    }
}
