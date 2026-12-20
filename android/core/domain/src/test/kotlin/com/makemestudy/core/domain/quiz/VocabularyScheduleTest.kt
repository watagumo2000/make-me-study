package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.AnswerRecord
import com.makemestudy.core.model.RecoveryTier
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VocabularyScheduleTest {

    private val start = Instant.parse("2026-12-11T00:00:00Z")

    /** [results]（正解か, 答えた時間）の順に、予定日が来るたびに答えた記録 */
    private fun answers(vararg results: Pair<Boolean, Duration?>): List<AnswerRecord> {
        val records = mutableListOf<AnswerRecord>()
        var at = start
        results.forEach { (correct, time) ->
            records += AnswerRecord("w", at, correct, RecoveryTier.WORDS, time)
            at = memories(records).dueAt
        }
        return records
    }

    private fun memories(records: List<AnswerRecord>) =
        VocabularySchedule.memories(records, setOf("w"), MemoryPlan.WORDS).getValue("w")

    private fun memoryAfter(vararg results: Pair<Boolean, Duration?>) = memories(answers(*results))

    @Test
    fun `答えの質は、正解かどうかと答えるまでの速さで決まる`() {
        assertEquals(5, VocabularySchedule.quality(correct = true, responseTime = 3.seconds))
        assertEquals(4, VocabularySchedule.quality(correct = true, responseTime = 6.seconds))
        assertEquals(3, VocabularySchedule.quality(correct = true, responseTime = 12.seconds))
        assertEquals(2, VocabularySchedule.quality(correct = false, responseTime = 2.seconds))
        // 答える時間を記録する前の正解は「ふつう」
        assertEquals(4, VocabularySchedule.quality(correct = true, responseTime = null))
    }

    @Test
    fun `英訳和訳は、答える速さではなく点数で間隔が決まる`() {
        fun memory(vararg scores: Int) = scores.fold(null as WordMemory?) { memory, score ->
            val at = memory?.dueAt ?: start
            val correct = TranslationScore.isPass(score)
            val answer = AnswerRecord("s", at, correct, RecoveryTier.TRANSLATION, 90.seconds, score)
            VocabularySchedule.next(memory, answer, MemoryPlan.TRANSLATION)
        }!!

        // 5点以下は3日後にもう一度、6点以上は7日後、9点以上は14日後
        assertEquals(3.days, memory(5).interval)
        assertEquals(7.days, memory(6).interval)
        assertEquals(14.days, memory(9).interval)
        // そのあとも、点が高いほど間隔が早く広がる
        assertTrue(memory(10, 10, 10).interval > memory(8, 8, 8).interval)
        assertTrue(memory(8, 8, 8).interval > memory(6, 6, 6).interval)
    }

    @Test
    fun `1点から10点まで、どの点にも目安がある`() {
        val scores = TranslationScore.Band.entries.flatMap { it.scores }.sorted()

        assertEquals((TranslationScore.MIN..TranslationScore.MAX).toList(), scores)
    }

    @Test
    fun `まちがえた単語は、1日、3日、7日と空け、そのあとは覚えやすさの倍率で広がる`() {
        val normal = 6.seconds
        assertEquals(1.days, memoryAfter(false to normal).interval)
        assertEquals(3.days, memoryAfter(false to normal, true to normal).interval)
        assertEquals(7.days, memoryAfter(false to normal, true to normal, true to normal).interval)
        val fourth = memoryAfter(false to normal, true to normal, true to normal, true to normal)
        assertEquals((7 * fourth.easiness).days.inWholeMinutes, fourth.interval.inWholeMinutes)
    }

    @Test
    fun `初めから知っていた単語は、7日（すぐ答えられたら14日）空ける`() {
        assertEquals(7.days, memoryAfter(true to 6.seconds).interval)
        assertEquals(14.days, memoryAfter(true to 2.seconds).interval)
        // ふつうの速さなら覚えやすさは 2.5 のまま → 7日 × 2.5 = 17.5日
        assertEquals(17.5.days, memoryAfter(true to 6.seconds, true to 6.seconds).interval)
    }

    @Test
    fun `予定よりずっと早く出して正解しても、間隔は広げない`() {
        val early = List(4) { AnswerRecord("w", start.plusSeconds(it * 3_600L), true, RecoveryTier.WORDS, 6.seconds) }

        assertEquals(7.days, memories(early).interval)
    }

    @Test
    fun `速く正解した単語ほど、間隔が早く広がる`() {
        val fast = memoryAfter(true to 2.seconds, true to 2.seconds, true to 2.seconds)
        val slow = memoryAfter(true to 15.seconds, true to 15.seconds, true to 15.seconds)

        assertTrue(fast.easiness > VocabularySchedule.INITIAL_EASINESS)
        assertTrue(slow.easiness < VocabularySchedule.INITIAL_EASINESS)
        assertTrue(fast.interval > slow.interval)
    }

    @Test
    fun `まちがえると最初に戻るが、1日は出ない`() {
        val memory = memoryAfter(true to 3.seconds, true to 3.seconds, false to 5.seconds)

        assertEquals(0, memory.repetitions)
        assertEquals(1.days, memory.interval)
        assertFalse(memory.lastCorrect)
        assertFalse(memory.isDue(memory.lastAnsweredAt.plusSeconds(23 * 3600)))
        assertTrue(memory.isDue(memory.lastAnsweredAt.plusSeconds(24 * 3600)))
    }

    @Test
    fun `覚えやすさには下限がある`() {
        val memory = memoryAfter(*Array(10) { false to 5.seconds })

        assertEquals(VocabularySchedule.MIN_EASINESS, memory.easiness, 0.0)
    }

    @Test
    fun `間隔が3週間以上になったら覚えた`() {
        val normal = 6.seconds
        assertFalse(memoryAfter(true to normal, true to normal).isMemorized) // 17.5日
        assertTrue(memoryAfter(true to normal, true to normal, true to normal).isMemorized) // 43.75日
    }

    @Test
    fun `指定した単語の記録だけを使う`() {
        val records = answers(true to 3.seconds) + AnswerRecord("grammar", start, true, RecoveryTier.SMALL)

        assertEquals(setOf("w"), VocabularySchedule.memories(records, setOf("w"), MemoryPlan.WORDS).keys)
    }

    @Test
    fun `勘で当たった単語は、まちがえた単語と同じ予定になる`() {
        val known = answers(true to 3.seconds, true to 3.seconds)
        fun memory(last: AnswerRecord) = memories(listOf(known.first(), last))

        assertEquals(memory(known.last().copy(correct = false)), memory(known.last().copy(guessed = true)))
    }
}
