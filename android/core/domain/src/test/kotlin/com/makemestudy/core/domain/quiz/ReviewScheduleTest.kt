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

    private fun history(vararg results: Boolean) = QuestionHistory.fromAnswers(answers("q", *results)).getValue("q")

    @Test
    fun `まちがえた問題は、短い間隔から広げていく`() {
        val grammar = ReviewSchedule.GRAMMAR
        assertEquals(3.days, grammar.interval(history(false)))
        assertEquals(5.days, grammar.interval(history(false, true)))
        assertEquals(12.days, grammar.interval(history(false, true, true)))
        // 途中でまちがえると、最初に戻る
        assertEquals(3.days, grammar.interval(history(false, true, true, false)))
        // いちばん長い間隔より先には広げない
        assertEquals(120.days, grammar.interval(history(false, *BooleanArray(20) { true })))
    }

    @Test
    fun `初めから知っていた問題は、まちがえたことのある問題より間隔を長くする`() {
        assertEquals(14.days, ReviewSchedule.GRAMMAR.interval(history(true)))
        assertEquals(45.days, ReviewSchedule.GRAMMAR.interval(history(true, true)))
        ReviewSchedule.entries.forEach { schedule ->
            assertTrue(schedule.interval(history(true)) >= schedule.interval(history(false, true)))
        }
    }

    @Test
    fun `内容を覚えやすい長文は、文法より長く間をあける`() {
        assertEquals(14.days, ReviewSchedule.READING.interval(history(false)))
        listOf(history(false), history(true), history(false, true), history(false, true, true)).forEach {
            assertTrue(ReviewSchedule.READING.interval(it) >= ReviewSchedule.GRAMMAR.interval(it))
        }
    }

    @Test
    fun `復習待ちが多いほど、復習の割合を増やす`() {
        val mix = ReviewMix(min = 0.2, max = 0.8, fullAt = 10)

        assertEquals(0.2, mix.share(0), 1e-9)
        assertEquals(0.5, mix.share(5), 1e-9)
        assertEquals(0.8, mix.share(10), 1e-9)
        assertEquals(0.8, mix.share(500), 1e-9)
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
        // 0日目にまちがえ、1日目・2日目に正解 → 最後に解いた2日目から12日後の14日目が予定日
        val grammar = ReviewSchedule.GRAMMAR
        val history = history(false, true, true)

        assertEquals(start.plusSeconds(14 * 86_400L), grammar.dueAt(history))
        assertFalse(grammar.isDue(history, start.plusSeconds(13 * 86_400L)))
        assertTrue(grammar.isDue(history, start.plusSeconds(14 * 86_400L)))
        assertFalse(grammar.isMemorized(history))
        assertTrue(grammar.isMemorized(history(false, true, true, true)))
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
