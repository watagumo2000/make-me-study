package com.makemestudy.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.makemestudy.core.data.database.MakeMeStudyDatabase
import com.makemestudy.core.data.question.AssetQuestionSource
import com.makemestudy.core.data.repository.DefaultQuestionRepository
import com.makemestudy.core.domain.quiz.QuestionPicker
import com.makemestudy.core.model.QuestionType
import com.makemestudy.core.model.RecoveryTier
import java.time.Instant
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class QuestionDataTest {

    private val dispatcher = StandardTestDispatcher()
    private val testScope = TestScope(dispatcher)
    private lateinit var database: MakeMeStudyDatabase
    private lateinit var source: AssetQuestionSource
    private lateinit var repository: DefaultQuestionRepository
    private val clock = MutableClock(Instant.parse("2026-12-10T00:00:00Z"))

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MakeMeStudyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        source = AssetQuestionSource(context, Json { ignoreUnknownKeys = true }, dispatcher)
        repository = DefaultQuestionRepository(source, database.answerDao(), QuestionPicker(), clock)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `同梱の問題データがすべて正しく読み込める`() = testScope.runTest {
        val questions = source.allQuestions()

        assertTrue("問題数: ${questions.size}", questions.size >= 60)
        assertEquals(questions.size, questions.map { it.id }.toSet().size)
        questions.forEach { q ->
            assertEquals("${q.id}: 選択肢は4つ", 4, q.choices.size)
            assertTrue("${q.id}: 解説が空", q.explanation.isNotBlank())
            assertTrue("${q.id}: レベルが範囲外", q.level in 1..4)
            if (q.type == QuestionType.SENTENCE_COMPLETION) {
                assertTrue("${q.id}: 穴埋めに空欄がない", "_____" in q.prompt)
            }
        }
    }

    @Test
    fun `一度まちがえた問題は、時間をおくと優先して出る`() = testScope.runTest {
        val first = repository.pickQuestions(count = 1).single()
        repository.recordAnswer(first.id, correct = false, tier = RecoveryTier.SMALL)

        // 直後は別の問題が出る
        assertFalse(repository.pickQuestions(count = 1).single().id == first.id)

        // 時間をおくと、まちがえた問題が最初に出る
        clock.advance(1.hours)
        assertEquals(first.id, repository.pickQuestions(count = 1).single().id)
    }

    @Test
    fun `最後に正解した問題は復習の対象から外れる`() = testScope.runTest {
        val q = repository.pickQuestions(count = 1).single()
        repository.recordAnswer(q.id, correct = false, tier = RecoveryTier.SMALL)
        clock.advance(1.hours)
        repository.recordAnswer(q.id, correct = true, tier = RecoveryTier.SMALL)
        clock.advance(1.hours)

        val history = database.answerDao().getHistory().single()
        assertEquals(2, history.attempts)
        assertEquals(1, history.correctCount)
        assertTrue(history.lastCorrect)
        assertFalse(repository.pickQuestions(count = 1).single().id == q.id)
    }
}
