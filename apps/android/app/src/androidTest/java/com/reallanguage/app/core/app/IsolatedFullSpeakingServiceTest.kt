package com.reallanguage.app.core.app

import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.reallanguage.app.BuildConfig
import com.reallanguage.app.core.designsystem.RlPaperBackground
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.core.network.HttpRequest
import com.reallanguage.app.core.network.HttpResponse
import com.reallanguage.app.core.network.HttpTransport
import com.reallanguage.app.core.session.SessionCredentialStore
import com.reallanguage.app.core.session.SessionRuntime
import com.reallanguage.app.core.session.StoredSession
import com.reallanguage.app.core.session.UrlConnectionSessionTransport
import com.reallanguage.app.feature.formation.data.FormationDatabase
import com.reallanguage.app.feature.formation.data.fixedSourceAccountHash
import com.reallanguage.app.feature.learning.data.AndroidFullSpeakingPayloadKeys
import com.reallanguage.app.feature.learning.data.AndroidLearningProgressStore
import com.reallanguage.app.feature.learning.data.CapturedReadSpeakAudio
import com.reallanguage.app.feature.learning.data.ReadSpeakAudioCapture
import com.reallanguage.app.feature.learning.domain.FixedLearningChapter
import com.reallanguage.app.feature.learning.domain.FixedLearningSentence
import com.reallanguage.app.testing.IsolatedLearningDatabaseContext
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import java.util.Collections
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

/**
 * Opt-in network test. Run only with an isolated API on the host forwarded to 127.0.0.1:3198,
 * a fresh lab login, and the two known synthesized AAC clips in files/visual-qa/spoken-input.
 * -e localSpeakingProbe retell-synthetic-3198 authorizes two ASR and two evaluation calls.
 * The chapter and fifth-round checkpoint are fixtures. The production route, VM, journal,
 * repository, HTTP responses and saved decisions are exercised, without opening a microphone.
 */
class IsolatedFullSpeakingServiceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val base = instrumentation.targetContext
    private val runId = "spoken-lab-${UUID.randomUUID()}"
    private val chapterId = UUID.randomUUID().toString()
    private val sentenceId = UUID.randomUUID().toString()
    private val runtime = SessionRuntime()
    private val directory = File(base.cacheDir, runId)
    private val database = IsolatedLearningDatabaseContext(base, runId)
    private val preferences = Collections.synchronizedSet(mutableSetOf<String>())
    private val context = object : FullSpeakingFixtureContext(database) {
        override fun getFilesDir() = File(directory, "files").apply { mkdirs() }
        override fun getCacheDir() = File(directory, "cache").apply { mkdirs() }
        override fun getNoBackupFilesDir() = File(directory, "private").apply { mkdirs() }
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
            val isolated = "$runId-$name"
            preferences.add(isolated)
            return base.getSharedPreferences(isolated, mode)
        }
    }
    private val mounted = mutableStateOf(false)
    private val captureCount = AtomicInteger()
    private val finished = AtomicInteger()
    private val requests = AtomicInteger()
    private val replies = CopyOnWriteArrayList<JSONObject>()
    private val problem = AtomicReference<String?>()
    private val service = UrlConnectionSessionTransport("http://127.0.0.1:3198", allowCleartextForLocalDevelopment = true)
    private val progress get() = AndroidLearningProgressStore(context, runtime, chapterId, sentenceId, "LR-06")

    @Test(timeout = 960_000)
    fun sevenThenSixUsesConfirmedTranscriptsAndRealFeedback() {
        assumeTrue("Live ASR and evaluation require explicit opt-in",
            InstrumentationRegistry.getArguments().getString("localSpeakingProbe") == PURPOSE)
        check(BuildConfig.DEBUG && base.packageName == "com.reallanguage.app")
        // Android can alias /data/data to /data/user/0. Resolve the app-owned
        // root first, then reject any symlinks below it.
        val input = File(base.filesDir.canonicalFile, "visual-qa/spoken-input")
        val session = File(input, "session.json")
        val files = listOf(File(input, "wrong.m4a"), File(input, "correct.m4a"))
        (files + session).forEach {
            check(it.isFile) { "Missing isolated input: ${it.name}" }
            check(it.canonicalFile == it.absoluteFile) { "Unexpected symbolic link in isolated input" }
        }
        check(directory.canonicalFile.parentFile == base.cacheDir.canonicalFile && directory.mkdir())
        var freshHash: String? = null
        try {
            val login = try {
                check(session.length() in 1..32_768L)
                runCatching { JSONObject(session.readText()) }.getOrNull() ?: error("Invalid laboratory session")
            } finally { check(session.delete()) }
            check(login.optString("labPurpose") == PURPOSE)
            val account = login.optString("accountId")
            val token = login.optString("accessToken")
            val ttl = login.optLong("ttlSec")
            check(account.isNotBlank() && token.isNotBlank() && ttl > 30)
            runtime.update(token, account, newSession = true, expiresInSeconds = ttl)
            val audio = files.mapIndexed { i, file ->
                check(file.length() in 1..100_000L)
                file.readBytes().also { check(sha(it) == CLIP_HASHES[i]) { "Only approved synthetic audio is permitted" } }
            }
            runBlocking(Dispatchers.IO) {
                val hash = fixedSourceAccountHash(account)
                check(AndroidFullSpeakingPayloadKeys().existing(hash, 1) == null) { "Use a fresh lab account" }
                freshHash = hash
                seed(account)
            }
            report("Starting two synthetic attempts on 127.0.0.1:3198")
            showProductionRoute(audio)
            waitEnabled("查看英文译文")
            touch("查看英文译文")
            waitEnabled("先自己试试")
            snapshot("00-translation-choice", dialog = true)
            touch("先自己试试")
            assertEquals(0, requests.get())
            attempt(0, "seven", "01-confirm-seven", "02-feedback-seven")
            touch("再练一次")
            attempt(1, "six", "03-confirm-six", "04-pass-six")
            assertEquals(1, captureCount.get())
            assertEquals(2, finished.get())
            assertEquals(4, requests.get())
            assertEquals(4, replies.size)
            healthy()
            report("PASS: seven rejected with meaning and highlighted error, six accepted and saved")
        } finally {
            files.forEach { if (it.exists()) check(it.delete()) }
            if (mounted.value) {
                compose.runOnIdle { mounted.value = false; compose.activity.viewModelStore.clear() }
                compose.waitForIdle()
            }
            runtime.clear()
            freshHash?.let { hash -> runBlocking(Dispatchers.IO) { AndroidFullSpeakingPayloadKeys().deleteAccount(hash) } }
            val path = database.getDatabasePath(DB).canonicalFile
            check(path.parentFile == base.cacheDir.canonicalFile && path.name.startsWith("$runId-"))
            check(database.deleteDatabase(DB) || !path.exists())
            synchronized(preferences) { preferences.toList() }.forEach { name ->
                check(name.startsWith("$runId-"))
                base.deleteSharedPreferences(name)
            }
            check(directory.canonicalFile.parentFile == base.cacheDir.canonicalFile && directory.name == runId)
            check(!directory.exists() || directory.deleteRecursively())
            context.assertMicrophonePermissionUnchanged()
        }
    }

    private suspend fun seed(account: String) {
        FormationDatabase(context).use { helper ->
            val db = helper.writableDatabase
            db.execSQL("insert into formation_flows values(?,?,'FIXED','DIARY','隔离语音验证')", arrayOf(account, runId))
            db.execSQL("insert into chapters values(?,?,?,0,'IN_PROGRESS')", arrayOf(account, runId, chapterId))
            db.execSQL("insert into fixed_sentences(account_id,chapter_id,unit_id,sentence_order,text_zh,text_en,role) " +
                "values(?,?,?,0,?,?,'FOCUS')", arrayOf(account, chapterId, sentenceId, CHINESE, ENGLISH))
        }
        check(progress.write(mapOf("version" to "1", "attemptIndex" to "4", "answerAudioPlayed" to "false",
            "transcript" to "", "feedbackZh" to "", "trainingCanContinue" to "false", "finalDecision" to "")))
    }

    private fun showProductionRoute(audio: List<ByteArray>) {
        val graph = ProductionAppGraph(context, runtime, HttpTransport { callService(it) },
            object : SessionCredentialStore {
                override suspend fun load(): StoredSession? = error("Lab session cannot read local credentials")
                override suspend fun save(session: StoredSession) = error("Lab session cannot save credentials")
                override suspend fun clear() = error("Lab session cannot clear credentials")
            }, fullSentenceSpeakingCaptureFactory = { _, owner ->
                check(owner === runtime && captureCount.incrementAndGet() == 1)
                object : ReadSpeakAudioCapture {
                    private val recording = AtomicBoolean()
                    override fun start(): Boolean = recording.compareAndSet(false, true)
                    override fun finish(): CapturedReadSpeakAudio {
                        check(recording.compareAndSet(true, false))
                        val index = finished.getAndIncrement()
                        val file = File(context.cacheDir, "synthetic-$index.m4a")
                        file.writeBytes(audio[index])
                        return CapturedReadSpeakAudio(file)
                    }
                    override fun cancel() { recording.set(false) }
                }
            })
        val chapter = FixedLearningChapter(chapterId, 1, listOf(FixedLearningSentence(sentenceId, ENGLISH, CHINESE, true)))
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            configureFocusedLearningWindow(it.window)
        }
        compose.waitUntil(5_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
        mounted.value = true
        compose.setContent { CompositionLocalProvider(
            LocalContext provides context, LocalActivityResultRegistryOwner provides context,
        ) { RlTheme { RlPaperBackground {
            if (mounted.value) HomeProductionFlow(graph, initialRoute =
                HomeDiaryRoute.FullSentenceSpeaking(chapter, sentenceId, "接人时间", emptyList()))
        } } } }
    }

    private fun attempt(index: Int, hour: String, confirmName: String, feedbackName: String) {
        waitEnabled("开始复述")
        assertEquals(1, captureCount.get())
        compose.onNodeWithText(CHINESE).assertIsDisplayed()
        compose.onNodeWithText(ENGLISH).assertDoesNotExist()
        touch("开始复述")
        waitEnabled("录完了")
        compose.onNodeWithTag("full-sentence-recording-status").assertIsDisplayed()
        touch("录完了")
        waitEnabled("确认并判断")
        val spoken = replies[2 * index].getString("transcript").trim()
        val edited = compose.onNode(hasSetTextAction()).performScrollTo().assertIsDisplayed()
            .fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        snapshot(confirmName)
        assertEquals(spoken, edited)
        assertEquals("could you pick me up at $hour", spoken.trimEnd('?', '!', '.').lowercase())
        assertEquals(index * 2 + 1, requests.get())
        touch("确认并判断")
        waitEnabled(if (index == 0) "再练一次" else "继续")
        val result = replies[2 * index + 1]
        snapshot(feedbackName)
        if (index == 0) {
            assertEquals("FAIL", result.getString("decision"))
            val meaning = result.getString("transcriptMeaningZh")
            val error = result.getString("transcriptErrorText")
            check(Regex("[七7]点").containsMatchIn(meaning) && meaning.contains("接"))
            check(error.contains("seven", ignoreCase = true))
            compose.onNodeWithText(ENGLISH).assertDoesNotExist()
            compose.onNodeWithText(result.getString("feedbackZh")).assertIsDisplayed()
            compose.onNodeWithText(meaning).performScrollTo().assertIsDisplayed()
            val paragraph = compose.onNodeWithText(spoken).assertIsDisplayed().fetchSemanticsNode()
                .config[SemanticsProperties.Text].single()
            val span = paragraph.spanStyles.single { it.item.background != Color.Unspecified }
            assertEquals(error, paragraph.text.substring(span.start, span.end))
            compose.onNodeWithTag("full-sentence-evaluation-passed").assertDoesNotExist()
        } else {
            assertEquals("PASS", result.getString("decision"))
            compose.onNodeWithText(ENGLISH).assertIsDisplayed()
            compose.onNodeWithTag("full-sentence-evaluation-passed").assertIsDisplayed()
            compose.onNodeWithText(replies[1].getString("transcriptMeaningZh")).assertDoesNotExist()
            compose.waitUntil(10_000) {
                runBlocking(Dispatchers.IO) { progress.read()?.get("finalDecision") == "PASS" }
            }
        }
        runBlocking(Dispatchers.IO) {
            FormationDatabase(context).use { helper ->
                helper.readableDatabase.rawQuery("select passed from full_speaking_result_drafts where account_id=? " +
                    "and chapter_id=? and sentence_id=?", arrayOf(runtime.accountId, chapterId, sentenceId)).use {
                    assertTrue(it.moveToFirst())
                    assertEquals(index, it.getInt(0))
                    assertFalse(it.moveToNext())
                }
            }
        }
    }

    private suspend fun callService(request: HttpRequest): HttpResponse {
        val position = requests.getAndIncrement()
        val expectedPath = if (position % 2 == 0) TRANSCRIBE else EVALUATE
        try {
            check(position in 0..3 && request.method == "POST" && request.path == expectedPath)
            check(request.headers["Authorization"] == "Bearer ${runtime.accessToken}")
            val body = JSONObject(request.body)
            check(body.getString("chapterId") == chapterId && body.getString("sentenceId") == sentenceId)
            check(body.getString("audioMimeType") == "audio/mp4")
            check(sha(Base64.getDecoder().decode(body.getString("audioBase64"))) == CLIP_HASHES[position / 2])
            if (expectedPath == EVALUATE) {
                check(body.getString("targetTextEn") == ENGLISH && body.getBoolean("targetHidden"))
                check(body.getBoolean("userTranscriptConfirmed") && !body.getBoolean("answerAudioPlayed"))
                check(body.getString("confirmedTranscript") == replies[position - 1].getString("transcript").trim())
            }
            report("POST $expectedPath (${position + 1}/4)")
            val response = service.execute(request)
            report("HTTP ${response.statusCode} $expectedPath")
            check(response.statusCode in 200..299)
            replies.add(JSONObject(response.body))
            return response
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            problem.compareAndSet(null, "Request ${position + 1} failed: ${e.javaClass.simpleName}")
            throw e
        }
    }

    private fun healthy() { problem.get()?.let { throw AssertionError(it) } }
    private fun waitEnabled(label: String) {
        compose.waitUntil(200_000) {
            healthy()
            runCatching { compose.onNodeWithText(label).assertIsDisplayed().assertIsEnabled() }.isSuccess
        }
    }
    private fun touch(label: String) =
        compose.onNodeWithText(label).assertIsEnabled().assertIsDisplayed().performTouchInput { click(center) }

    private fun report(message: String) {
        instrumentation.sendStatus(2, Bundle().apply { putString("stream", "\n[synthetic-3198] $message\n") })
    }

    private fun snapshot(name: String, dialog: Boolean = false) {
        compose.waitForIdle()
        val automation = instrumentation.uiAutomation
        automation.waitForIdle(200, 5_000)
        if (dialog) {
            compose.onNodeWithText("要看英文译文吗？").assertIsDisplayed()
            check(automation.rootInActiveWindow?.packageName?.toString() == base.packageName)
        } else compose.activityRule.scenario.onActivity { check(it.hasWindowFocus()) }
        val bitmap = requireNotNull(automation.takeScreenshot())
        try {
            val folder = File(base.filesDir, "visual-qa/spoken-results")
            check(folder.isDirectory || folder.mkdirs())
            File(folder, "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally { bitmap.recycle() }
    }

    private fun sha(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private companion object {
        const val PURPOSE = "retell-synthetic-3198"
        const val DB = "real-language-learning.db"
        const val ENGLISH = "Could you pick me up at six?"
        const val CHINESE = "你能六点来接我吗？"
        const val TRANSCRIBE = "/api/v1/learning/speaking-transcriptions"
        const val EVALUATE = "/api/v1/learning/full-sentence-speaking-evaluations"
        val CLIP_HASHES = listOf(
            "1d194097036be4f4398327895a1b02856495d1577f0b41fb4c94d603ff60c8c4",
            "a37353e4925ac10fd87e13aeeb2ab6132bb252b5f7074e51491ffbddd93b3ed0",
        )
    }
}
