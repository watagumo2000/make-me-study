package com.makemestudy.guard.policy

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageAccumulatorTest {

    private val accumulator = UsageAccumulator(flushThreshold = 30.seconds)

    @Test
    fun `しきい値までためてから、まとめて保存する`() {
        repeat(29) {
            assertTrue(accumulator.record("sns", 1.seconds, balance = 10.minutes).isEmpty())
        }

        val chunks = accumulator.record("sns", 1.seconds, balance = 10.minutes)

        assertEquals(listOf(UsageChunk("sns", 30.seconds)), chunks)
    }

    @Test
    fun `アプリが変わったら、それまでの分を保存する`() {
        repeat(5) { accumulator.record("sns", 1.seconds, balance = 10.minutes) }

        val chunks = accumulator.record("video", 1.seconds, balance = 10.minutes)

        assertEquals(listOf(UsageChunk("sns", 5.seconds)), chunks)
        assertEquals(UsageChunk("video", 1.seconds), accumulator.flush())
    }

    @Test
    fun `使うのをやめたら、それまでの分を保存する`() {
        repeat(3) { accumulator.record("sns", 1.seconds, balance = 10.minutes) }

        val chunks = accumulator.record(null, 1.seconds, balance = 10.minutes)

        assertEquals(listOf(UsageChunk("sns", 3.seconds)), chunks)
    }

    @Test
    fun `たまった時間が残高に届いたら、すぐ保存する`() {
        repeat(4) { accumulator.record("sns", 1.seconds, balance = 5.seconds) }

        val chunks = accumulator.record("sns", 1.seconds, balance = 5.seconds)

        assertEquals(listOf(UsageChunk("sns", 5.seconds)), chunks)
    }

    @Test
    fun `残高0のときはためない`() {
        assertTrue(accumulator.record("sns", 1.seconds, balance = Duration.ZERO).isEmpty())
        assertNull(accumulator.flush())
    }

    @Test
    fun `取り出した後は空になる`() {
        accumulator.record("sns", 2.seconds, balance = 10.minutes)

        assertEquals(UsageChunk("sns", 2.seconds), accumulator.flush())
        assertNull(accumulator.flush())
    }
}
