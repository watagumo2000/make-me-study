package com.makemestudy.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.makemestudy.core.data.database.MakeMeStudyDatabase
import com.makemestudy.core.data.database.toModel
import com.makemestudy.core.data.question.DefaultQuestionSource
import com.makemestudy.core.data.repository.DefaultQuestionRepository
import com.makemestudy.core.domain.economy.EconomyRules
import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.domain.quiz.QuestionPicker
import com.makemestudy.core.domain.quiz.SkillLevelCalculator
import com.makemestudy.core.domain.quiz.wordOrderTokens
import com.makemestudy.core.model.QuestionHistory
import com.makemestudy.core.model.QuestionType
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.testing.MutableClock
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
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
    private lateinit var source: DefaultQuestionSource
    private lateinit var repository: DefaultQuestionRepository
    private val clock = MutableClock(Instant.parse("2026-12-10T00:00:00Z"))

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MakeMeStudyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        // 配信中のパック（リポジトリの content/packs）も、ダウンロード済みとして一緒に確かめる
        val store = downloadedPackStore(context)
        CONTENT_PACKS.listFiles { file -> file.extension == "json" }.orEmpty().forEach { file ->
            store.write(file.nameWithoutExtension, file.readBytes())
        }
        source = questionSource(context, dispatcher, store)
        repository = DefaultQuestionRepository(
            source,
            database.answerDao(),
            QuestionPicker(),
            SkillLevelCalculator(),
            TimeEconomy(EconomyRules(zone = ZoneOffset.UTC)),
            clock,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `同梱と配信中の問題データがすべて正しく読み込める`() = testScope.runTest {
        val questions = source.allQuestions()

        assertEquals("読み込めなかったパック", emptyList<String>(), source.skippedPacks())

        assertTrue("問題数: ${questions.size}", questions.size >= 60)
        assertEquals(questions.size, questions.map { it.id }.toSet().size)
        questions.forEach { q ->
            assertTrue("${q.id}: 解説が空", q.explanation.isNotBlank())
            assertTrue("${q.id}: レベルが範囲外", q.level in 1..4)
            when (q.type) {
                QuestionType.WORD_ORDER -> {
                    assertTrue("${q.id}: 並べ替えの語句は3つ以上", q.choices.size >= 3)
                    assertTrue("${q.id}: 並べ替えの文は大文字で始める", q.choices.first().first().isUpperCase())
                    assertTrue("${q.id}: 並べ替えの文は記号で終える", q.choices.last().last() in ".?!")
                    // ほかの正しい並びは、同じ語句を並べ替えたもの（書きまちがいがあると、正解にならない）
                    fun wordsOf(sentence: String) = sentence.lowercase().split(" ").sorted()
                    val tokens = q.wordOrderTokens().joinToString(" ")
                    q.alternatives.forEach {
                        assertEquals("${q.id}: ほかの並びの語句がちがう", wordsOf(tokens), wordsOf(it))
                    }
                }

                QuestionType.TRANSLATION_JA_EN, QuestionType.TRANSLATION_EN_JA -> {
                    val english = if (q.type == QuestionType.TRANSLATION_JA_EN) q.answer else q.prompt
                    assertTrue("${q.id}: 英文は大文字で始める", english.first().isUpperCase())
                    assertTrue("${q.id}: 英文は記号で終える", english.last() in ".?!")
                }

                QuestionType.LISTENING_RESPONSE -> {
                    assertEquals("${q.id}: 応答問題の選択肢は3つ", 3, q.choices.size)
                    assertFalse("${q.id}: 日本語訳がない", q.translation.isNullOrBlank())
                    assertEquals("${q.id}: 選択肢の訳がない", 3, q.choiceNotes.count { it.isNotBlank() })
                    (q.choices + q.prompt).forEach {
                        assertTrue("${q.id}: 読み上げる文は記号で終える（$it）", it.last() in ".?!")
                    }
                }

                else -> assertEquals("${q.id}: 選択肢は4つ", 4, q.choices.size)
            }
            if (q.type == QuestionType.SENTENCE_COMPLETION) {
                assertTrue("${q.id}: 穴埋めに空欄がない", "_____" in q.prompt)
            }
            if (q.type == QuestionType.TEXT_COMPLETION) {
                assertTrue("${q.id}: 本文に空欄 ${q.prompt} がない", q.prompt in q.passage!!.text)
            }
            // 答えたあとに見せる、日本語訳と選択肢の意味
            if (q.type == QuestionType.SENTENCE_COMPLETION || q.type == QuestionType.READING_COMPREHENSION) {
                assertFalse("${q.id}: 日本語訳がない", q.translation.isNullOrBlank())
            }
            if (q.type == QuestionType.VOCABULARY_EN_JA || q.type == QuestionType.VOCABULARY_JA_EN) {
                assertEquals("${q.id}: 選択肢の意味がない", q.choices.size, q.choiceNotes.count { it.isNotBlank() })
            }
            if (q.type == QuestionType.READING_COMPREHENSION) {
                assertEquals("${q.id}: 選択肢の訳がない", q.choices.size, q.choiceNotes.size)
            }
            q.passage?.let { assertFalse("${it.id}: 本文の訳がない", it.translation.isNullOrBlank()) }
            assertEquals("${q.id}: 本文があるのは長文の問題だけ", q.type.usesPassage, q.passage != null)
        }
        // 同じ種類の単独の問題で、問題文が重複していない（ファイルをまたいで同じ問題を書いていない）
        questions.filter { it.passage == null }.groupBy { it.type }.forEach { (type, sameType) ->
            val duplicated = sameType.groupBy { it.prompt }.filterValues { it.size > 1 }.keys
            assertTrue("$type の問題文が重複している: $duplicated", duplicated.isEmpty())
        }
        val passages = questions.mapNotNull { it.passage }.distinct()
        assertTrue("本文の数: ${passages.size}", passages.size >= 10)
        assertEquals("本文の id が重複している", passages.size, passages.map { it.id }.toSet().size)
        passages.forEach { p ->
            assertTrue("${p.id}: 本文が空", p.text.isNotBlank())
            assertTrue("${p.id}: 設問は2つ以上", questions.count { it.passage == p } >= 2)
        }
    }

    @Test
    fun `一度まちがえた問題は、3日たつまで出さず、たつと復習として出る`() = testScope.runTest {
        val first = repository.pickQuestions(RecoveryTier.SMALL).single()
        repository.recordAnswer(first.id, correct = false, tier = RecoveryTier.SMALL)

        suspend fun appears() = List(40) { repository.pickQuestions(RecoveryTier.SMALL).single().id }.contains(first.id)

        clock.advance(2.days)
        assertFalse(appears())

        clock.advance(1.days)
        assertTrue(appears())
    }

    @Test
    fun `勘で当たったという申告を保存し、取り消せる`() = testScope.runTest {
        val question = repository.pickQuestions(RecoveryTier.SMALL).single()
        val id = repository.recordAnswer(question.id, correct = true, tier = RecoveryTier.SMALL)
        suspend fun saved() = database.answerDao().getAll().single().toModel()
        assertFalse(saved().guessed)

        repository.setGuessed(id, true)
        assertTrue(saved().guessed)
        assertFalse(saved().known)

        repository.setGuessed(id, false)
        assertTrue(saved().known)
    }

    @Test
    fun `長文は、まちがえた本文もすぐには出し直さない`() = testScope.runTest {
        val seen = mutableListOf<String?>()
        repeat(10) {
            val passage = repository.pickQuestions(RecoveryTier.READING)
            seen += passage.first().passage?.id
            passage.forEach { repository.recordAnswer(it.id, correct = false, tier = RecoveryTier.READING) }
            clock.advance(12.hours)
        }

        assertEquals("$seen", seen.size, seen.toSet().size)
    }

    @Test
    fun `解答の記録から、正解の数と続けて正解した数を数える`() = testScope.runTest {
        val q = repository.pickQuestions(RecoveryTier.SMALL).single()
        repository.recordAnswer(q.id, correct = false, tier = RecoveryTier.SMALL)
        clock.advance(1.hours)
        repository.recordAnswer(q.id, correct = true, tier = RecoveryTier.SMALL)

        val history = QuestionHistory.fromAnswers(database.answerDao().getAll().map { it.toModel() }).values.single()
        assertEquals(2, history.attempts)
        assertEquals(1, history.correctCount)
        assertTrue(history.lastCorrect)
        assertEquals(1, history.correctStreak)
    }

    @Test
    fun `じっくりは本文2つ分の設問を、本文ごとにまとめて出す`() = testScope.runTest {
        val questions = repository.pickQuestions(RecoveryTier.LARGE)

        assertTrue(questions.all { it.type.usesPassage })
        val passageIds = questions.map { it.passage?.id }
        assertEquals(2, passageIds.distinct().size)
        // 1つ目の本文の設問がすべて終わってから、2つ目の本文に進む
        assertEquals(1, passageIds.zipWithNext().count { (a, b) -> a != b })
    }

    @Test
    fun `リスニングは応答問題だけを出す`() = testScope.runTest {
        val questions = repository.pickQuestions(RecoveryTier.LISTENING)

        assertEquals(5, questions.size)
        assertTrue(questions.all { it.type == QuestionType.LISTENING_RESPONSE })
        assertTrue(repository.pickQuestions(RecoveryTier.GRAMMAR).none { it.type.isListening })
    }

    @Test
    fun `さっととしっかりには長文の問題を出さない`() = testScope.runTest {
        assertTrue(repository.pickQuestions(RecoveryTier.SMALL).none { it.passage != null })
        assertTrue(repository.pickQuestions(RecoveryTier.MEDIUM).none { it.passage != null })
    }

    private companion object {
        /** テストはモジュールのフォルダ（android/core/data）で動くので、そこからの相対パス */
        val CONTENT_PACKS = File("../../../content/packs")
    }
}
