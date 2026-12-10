package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionHistory
import com.makemestudy.core.model.QuestionType
import java.time.Instant
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionPickerTest {

    private val picker = QuestionPicker()
    private val now = Instant.parse("2026-12-10T00:00:00Z")

    private fun question(id: String, level: Int = 1) = Question(
        id = id,
        type = QuestionType.SENTENCE_COMPLETION,
        level = level,
        prompt = "prompt $id",
        choices = listOf("a", "b", "c", "d"),
        answerIndex = 0,
        explanation = "",
    )

    private fun history(id: String, minutesAgo: Long, lastCorrect: Boolean) = id to QuestionHistory(
        questionId = id,
        attempts = 1,
        correctCount = if (lastCorrect) 1 else 0,
        lastAnsweredAt = now.minusSeconds(minutesAgo * 60),
        lastCorrect = lastCorrect,
    )

    private fun pickIds(
        questions: List<Question>,
        history: Map<String, QuestionHistory>,
        count: Int,
        maxLevel: Int = 4,
    ) = picker.pick(questions, history, count, maxLevel, now, Random(42)).map { it.id }

    @Test
    fun `まちがえた問題、未出題、正解済みの順に選ぶ`() {
        val questions = listOf(question("correct"), question("new"), question("wrong"))
        val history = mapOf(
            history("correct", minutesAgo = 120, lastCorrect = true),
            history("wrong", minutesAgo = 120, lastCorrect = false),
        )

        assertEquals(listOf("wrong", "new", "correct"), pickIds(questions, history, count = 3))
    }

    @Test
    fun `直近に解いた問題はまちがえていても後回しにする`() {
        val questions = listOf(question("justNow"), question("new"))
        val history = mapOf(history("justNow", minutesAgo = 5, lastCorrect = false))

        assertEquals(listOf("new", "justNow"), pickIds(questions, history, count = 2))
    }

    @Test
    fun `正解済みの問題は解いたのが古い順`() {
        val questions = listOf(question("newer"), question("older"))
        val history = mapOf(
            history("newer", minutesAgo = 60, lastCorrect = true),
            history("older", minutesAgo = 600, lastCorrect = true),
        )

        assertEquals(listOf("older", "newer"), pickIds(questions, history, count = 2))
    }

    @Test
    fun `レベルの上限より難しい問題は出さない`() {
        val questions = listOf(question("easy", level = 1), question("hard", level = 3))

        assertEquals(listOf("easy"), pickIds(questions, emptyMap(), count = 2, maxLevel = 2))
    }

    @Test
    fun `問題が足りなければあるだけ返し、同じ問題は2回入らない`() {
        val questions = listOf(question("a"), question("b"))

        val picked = pickIds(questions, emptyMap(), count = 5)

        assertEquals(2, picked.size)
        assertEquals(picked.toSet().size, picked.size)
    }

    @Test
    fun `シャッフルしても正解の位置を正しく追跡する`() {
        val q = question("q").copy(choices = listOf("right", "w1", "w2", "w3"), answerIndex = 0)

        repeat(20) { seed ->
            val presented = q.present(Random(seed))
            assertEquals("right", presented.choices[presented.correctIndex])
            assertTrue(presented.isCorrect(presented.correctIndex))
            assertEquals(q.choices.toSet(), presented.choices.toSet())
        }
    }
}
