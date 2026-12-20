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

    /** 0日目から1日ずつ、[results]（正解か, 答えた時間）の順に答えた記録 */
    private fun answers(vararg results: Pair<Boolean, Duration?>) = results.mapIndexed { day, (correct, time) ->
        AnswerRecord("w", start.plusSeconds(day * 86_400L), correct, RecoveryTier.WORDS, time)
    }

    private fun memoryAfter(vararg results: Pair<Boolean, Duration?>) =
        VocabularySchedule.memories(answers(*results), setOf("w"), MemoryPlan.WORDS).getValue("w")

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
        fun memory(vararg scores: Int) = scores.foldIndexed(null as WordMemory?) { day, memory, score ->
            val at = start.plusSeconds(day * 86_400L)
            val correct = TranslationScore.isPass(score)
            val answer = AnswerRecord("s", at, correct, RecoveryTier.TRANSLATION, 90.seconds, score)
            VocabularySchedule.next(memory, answer, MemoryPlan.TRANSLATION)
        }!!

        // 5点以下は3日後にもう一度、6点以上は7日後
        assertEquals(3.days, memory(5).interval)
        assertEquals(7.days, memory(6).interval)
        // 3回目からは、点が高いほど間隔が早く広がる
        assertTrue(memory(10, 10, 10).interval > memory(8, 8, 8).interval)
        assertTrue(memory(8, 8, 8).interval > memory(6, 6, 6).interval)
    }

    @Test
    fun `1点から10点まで、どの点にも目安がある`() {
        val scores = TranslationScore.Band.entries.flatMap { it.scores }.sorted()

        assertEquals((TranslationScore.MIN..TranslationScore.MAX).toList(), scores)
    }

    @Test
    fun `正解が続くと、3日、7日、そのあとは覚えやすさの倍率で広がる`() {
        val normal = 6.seconds
        assertEquals(3.days, memoryAfter(true to normal).interval)
        assertEquals(7.days, memoryAfter(true to normal, true to normal).interval)
        // ふつうの速さなら覚えやすさは 2.5 のまま → 7日 × 2.5 = 17.5日
        assertEquals(17.5.days, memoryAfter(true to normal, true to normal, true to normal).interval)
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
        assertFalse(memoryAfter(true to normal, true to normal, true to normal).isMemorized) // 17.5日
        assertTrue(memoryAfter(true to normal, true to normal, true to normal, true to normal).isMemorized) // 43.75日
    }

    @Test
    fun `指定した単語の記録だけを使う`() {
        val records = answers(true to 3.seconds) + AnswerRecord("grammar", start, true, RecoveryTier.SMALL)

        assertEquals(setOf("w"), VocabularySchedule.memories(records, setOf("w"), MemoryPlan.WORDS).keys)
    }

    @Test
    fun `勘で当たった単語は、まちがえた単語と同じ予定になる`() {
        val known = answers(true to 3.seconds, true to 3.seconds)
        fun memory(last: AnswerRecord) =
            VocabularySchedule.memories(listOf(known.first(), last), setOf("w"), MemoryPlan.WORDS).getValue("w")

        assertEquals(memory(known.last().copy(correct = false)), memory(known.last().copy(guessed = true)))
    }
}
