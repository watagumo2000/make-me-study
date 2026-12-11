package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.AnswerRecord
import com.makemestudy.core.model.QuestionHistory
import com.makemestudy.core.model.RecoveryTier
import java.time.Instant
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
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
        assertEquals(30.minutes, ReviewSchedule.interval(correctStreak = 0))
        assertEquals(1.days, ReviewSchedule.interval(correctStreak = 1))
        assertEquals(3.days, ReviewSchedule.interval(correctStreak = 2))
        assertEquals(7.days, ReviewSchedule.interval(correctStreak = 3))
        assertEquals(60.days, ReviewSchedule.interval(correctStreak = 6))
        // いちばん長い間隔より先には広げない
        assertEquals(60.days, ReviewSchedule.interval(correctStreak = 20))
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
        // 0日目・1日目に正解（2回続けて正解）→ 最後に解いた1日目から3日後の4日目が予定日
        val history = QuestionHistory.fromAnswers(answers("q", true, true)).getValue("q")

        assertEquals(start.plusSeconds(4 * 86_400L), ReviewSchedule.dueAt(history))
        assertFalse(ReviewSchedule.isDue(history, start.plusSeconds(3 * 86_400L)))
        assertTrue(ReviewSchedule.isDue(history, start.plusSeconds(4 * 86_400L)))
        assertFalse(ReviewSchedule.isMemorized(history))
        assertTrue(ReviewSchedule.isMemorized(history.copy(correctStreak = ReviewSchedule.MEMORIZED_STREAK)))
    }
}
