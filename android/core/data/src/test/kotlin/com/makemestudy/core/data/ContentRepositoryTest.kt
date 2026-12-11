package com.makemestudy.core.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.makemestudy.core.data.content.ContentApi
import com.makemestudy.core.data.content.DefaultContentRepository
import com.makemestudy.core.data.question.DefaultQuestionSource
import com.makemestudy.core.data.question.DownloadedPackStore
import com.makemestudy.core.data.question.QuestionPackParser
import com.makemestudy.core.model.ContentSyncResult
import com.makemestudy.core.testing.MutableClock
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * 問題パックのダウンロード。MockWebServer（PC の中で動く小さな HTTP サーバー）を配信元の代わりにする。
 * Web でいう、msw などで API をモックしてテストするのと同じ。
 */
@RunWith(RobolectricTestRunner::class)
class ContentRepositoryTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val server = MockWebServer()
    private val clock = MutableClock(Instant.parse("2026-12-10T00:00:00Z"))

    /** 配信元に置いてあるファイル（content/ からのパス → 中身） */
    private val files = mutableMapOf<String, String>()

    private lateinit var store: DownloadedPackStore
    private lateinit var source: DefaultQuestionSource

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath.removePrefix("/content/")
                return files[path]?.let { MockResponse(code = 200, body = it) } ?: MockResponse(code = 404)
            }
        }
        server.start()
        store = downloadedPackStore(context)
        source = questionSource(context, Dispatchers.IO, store)
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun TestScope.repository(): DefaultContentRepository {
        val api = Retrofit.Builder()
            .baseUrl(server.url("/content/"))
            .client(OkHttpClient())
            .addConverterFactory(testJson.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ContentApi::class.java)
        val preferences = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            File(context.filesDir, "test.preferences_pb")
        }
        return DefaultContentRepository(
            api = api,
            store = store,
            parser = QuestionPackParser(testJson),
            source = source,
            preferences = preferences,
            clock = clock,
            ioDispatcher = Dispatchers.IO,
        )
    }

    private fun pack(packId: String, vararg questionIds: String) = """
        {
          "schemaVersion": 1,
          "packId": "$packId",
          "questions": [
            ${questionIds.joinToString(",") { question(it) }}
          ]
        }
    """.trimIndent()

    private fun question(id: String) = """
        { "id": "$id", "type": "SENTENCE_COMPLETION", "level": 3, "prompt": "word $id _____.",
          "choices": ["a", "b", "c", "d"], "answer": 0, "explanation": "説明" }
    """.trimIndent()

    /** 配信元にパックを置き、一覧（index.json）を作り直す */
    private fun publish(vararg packs: Pair<String, String>, wrongHashFor: String? = null) {
        files.keys.removeAll { it.startsWith("packs/") }
        val entries = packs.map { (packId, text) ->
            files["packs/$packId.json"] = text
            val hash = if (packId == wrongHashFor) "0".repeat(64) else DownloadedPackStore.sha256(text.toByteArray())
            """{ "packId": "$packId", "path": "packs/$packId.json", "sha256": "$hash" }"""
        }
        files["index.json"] = """{ "schemaVersion": 1, "packs": [${entries.joinToString(",")}] }"""
    }

    private suspend fun questionIds() = source.allQuestions().map { it.id }.toSet()

    @Test
    fun `新しいパックを入れて、出題に使えるようにする`() = runTest {
        val bundled = source.allQuestions().size
        publish("extra-1" to pack("extra-1", "x-1", "x-2"))
        val repository = repository()

        val result = repository.sync()

        assertEquals(ContentSyncResult.Success(added = 1, updated = 0, removed = 0, rejected = emptyList()), result)
        assertTrue(questionIds().containsAll(listOf("x-1", "x-2")))
        val status = repository.status.first()
        assertEquals(bundled + 2, status.totalQuestions)
        assertEquals(1, status.downloadedPacks)
        assertEquals(clock.instant(), status.lastSyncedAt)
        assertNull(status.lastError)
    }

    @Test
    fun `変わっていないパックはダウンロードし直さず、変わったら入れ直し、なくなったら消す`() = runTest {
        val repository = repository()
        publish("extra-1" to pack("extra-1", "x-1"), "extra-2" to pack("extra-2", "y-1"))
        repository.sync()
        val requestsAfterFirst = server.requestCount

        // 何も変わっていなければ、一覧だけ取る
        val unchanged = repository.sync() as ContentSyncResult.Success
        assertTrue(!unchanged.changed)
        assertEquals(requestsAfterFirst + 1, server.requestCount)

        // extra-1 の中身が変わり、extra-2 は配信が終わった
        publish("extra-1" to pack("extra-1", "x-1", "x-3"))
        val changed = repository.sync()

        assertEquals(ContentSyncResult.Success(added = 0, updated = 1, removed = 1, rejected = emptyList()), changed)
        val ids = questionIds()
        assertTrue("x-3" in ids)
        assertTrue("y-1" !in ids)
    }

    @Test
    fun `形式がまちがったパックや、届く途中で壊れたパックは入れない`() = runTest {
        publish(
            "broken" to """{ "schemaVersion": 1, "packId": "broken", "questions": [ { "id": "b-1" } ] }""",
            "corrupted" to pack("corrupted", "c-1"),
            "good" to pack("good", "g-1"),
            wrongHashFor = "corrupted",
        )

        val result = repository().sync() as ContentSyncResult.Success

        assertEquals(1, result.added)
        assertEquals(listOf("broken", "corrupted"), result.rejected.map { it.substringBefore(":") })
        assertEquals(setOf("good"), store.installedHashes().keys)
    }

    @Test
    fun `入れ直しに失敗したら、前の版を使い続ける`() = runTest {
        val repository = repository()
        publish("extra-1" to pack("extra-1", "x-1"))
        repository.sync()

        publish("extra-1" to pack("extra-1", "x-1", "x-2"), wrongHashFor = "extra-1")
        val result = repository.sync() as ContentSyncResult.Success

        assertEquals(0, result.removed)
        assertEquals(1, result.rejected.size)
        assertTrue("x-1" in questionIds())
    }

    @Test
    fun `同梱の問題と id が重なるパックは使わない`() = runTest {
        publish("clash" to pack("clash", "v-ej-001"))
        val repository = repository()

        repository.sync()

        assertEquals(1, questionIds().count { it == "v-ej-001" })
        assertEquals(listOf("clash"), repository.status.first().skippedPacks.map { it.substringBefore(":") })
    }

    @Test
    fun `同梱のパックと同じ packId なら、同梱の方の代わりに使う`() = runTest {
        // 同梱の starter パックを、問題1つだけの版に差し替える
        publish("starter" to pack("starter", "v-ej-001"))
        val before = source.allQuestions().size

        repository().sync()

        val after = source.allQuestions()
        assertTrue(after.size < before)
        assertEquals("word v-ej-001 _____.", after.single { it.id == "v-ej-001" }.prompt)
        assertTrue(after.none { it.id == "v-ej-002" })
    }

    @Test
    fun `配信元につながらなければ失敗を記録し、入れたパックはそのまま使う`() = runTest {
        val repository = repository()
        publish("extra-1" to pack("extra-1", "x-1"))
        repository.sync()

        files.clear()
        val result = repository.sync()

        assertTrue(result is ContentSyncResult.Failure)
        assertTrue("x-1" in questionIds())
        val status = repository.status.first()
        assertTrue(status.lastError!!.contains("404"))
        assertEquals(clock.instant(), status.lastSyncedAt)
    }

    @Test
    fun `配信元の外を指すパスは取りに行かない`() = runTest {
        files["index.json"] = """
            { "schemaVersion": 1, "packs": [ { "packId": "evil", "path": "../secret.json", "sha256": "${"0".repeat(
            64,
        )}" } ] }
        """.trimIndent()

        val result = repository().sync() as ContentSyncResult.Success

        assertEquals(1, result.rejected.size)
        assertEquals(1, server.requestCount)
    }
}
