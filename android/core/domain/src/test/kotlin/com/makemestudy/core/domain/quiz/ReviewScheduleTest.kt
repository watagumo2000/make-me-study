package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.AnswerRecord
import com.makemestudy.core.model.QuestionHistory
import com.makemestudy.core.model.RecoveryTier
import java.time.Instant
import kotlin.time.Duration.Companion.days
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewScheduleTest {

    private val start = Instant.parse("2026-12-11T00:00:00Z")

    private fun answers(questionId: String, vararg results: Boolean) = results.mapIndexed { day, correct ->
        AnswerRecord(questionId, start.plusSeconds(day * 86_400L), correct, RecoveryTier.SMALL)
    }

    @Test
    fun `正解が続くほど間隔が広がり、まちがえると最初に戻る`() {
        val grammar = ReviewSchedule.GRAMMAR
        assertEquals(3.days, grammar.interval(correctStreak = 0))
        assertEquals(7.days, grammar.interval(correctStreak = 1))
        assertEquals(14.days, grammar.interval(correctStreak = 2))
        assertEquals(120.days, grammar.interval(correctStreak = 5))
        // いちばん長い間隔より先には広げない
        assertEquals(120.days, grammar.interval(correctStreak = 20))
    }

    @Test
    fun `内容を覚えやすい長文は、文法より長く間をあける`() {
        assertEquals(14.days, ReviewSchedule.READING.interval(correctStreak = 0))
        (0..5).forEach { streak ->
            assertTrue(ReviewSchedule.READING.interval(streak) >= ReviewSchedule.GRAMMAR.interval(streak))
        }
    }

    @Test
    fun `解答の記録から、最後に続けて正解した回数を数える`() {
        val records = answers("q", true, false, true, true) + answers("other", true)

        val history = QuestionHistory.fromAnswers(records)

        val q = history.getValue("q")
        assertEquals(4, q.attempts)
        assertEquals(3, q.correctCount)
        assertEquals(2, q.correctStreak)
        assertEquals(start.plusSeconds(3 * 86_400L), q.lastAnsweredAt)
        assertEquals(1, history.getValue("other").correctStreak)
    }

    @Test
    fun `最後にまちがえていれば、続けて正解した回数は0`() {
        assertEquals(0, QuestionHistory.fromAnswers(answers("q", true, true, false)).getValue("q").correctStreak)
    }

    @Test
    fun `予定日と、覚えたかどうか`() {
        // 0日目・1日目に正解（2回続けて正解）→ 最後に解いた1日目から14日後の15日目が予定日
        val grammar = ReviewSchedule.GRAMMAR
        val history = QuestionHistory.fromAnswers(answers("q", true, true)).getValue("q")

        assertEquals(start.plusSeconds(15 * 86_400L), grammar.dueAt(history))
        assertFalse(grammar.isDue(history, start.plusSeconds(14 * 86_400L)))
        assertTrue(grammar.isDue(history, start.plusSeconds(15 * 86_400L)))
        assertFalse(grammar.isMemorized(history))
        assertTrue(grammar.isMemorized(history.copy(correctStreak = grammar.memorizedStreak)))
    }

    @Test
    fun `勘で当たった問題は、まちがえた問題と同じ間隔で出し直す`() {
        val records = answers("q", true, true)
        val guessed = QuestionHistory.fromAnswers(listOf(records[0], records[1].copy(guessed = true))).getValue("q")

        assertEquals(0, guessed.correctStreak)
        assertFalse(guessed.lastCorrect)
        assertEquals(start.plusSeconds((1 + 3) * 86_400L), ReviewSchedule.GRAMMAR.dueAt(guessed))
    }
}
