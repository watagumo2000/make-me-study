package com.makemestudy.core.designsystem.format

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Test

class DurationFormatTest {

    @Test
    fun `1時間未満は分と秒`() {
        assertEquals("0:00", Duration.ZERO.toClockText())
        assertEquals("0:36", 36.seconds.toClockText())
        assertEquals("13:00", 13.minutes.toClockText())
    }

    @Test
    fun `1時間以上は時間も出す`() {
        assertEquals("1:05:03", (1.hours + 5.minutes + 3.seconds).toClockText())
    }

    @Test
    fun `秒未満は切り捨てる`() {
        assertEquals("0:59", 59_999.milliseconds.toClockText())
    }

    @Test
    fun `増減は符号付き`() {
        assertEquals("+3:00", 3.minutes.toSignedClockText())
        assertEquals("−1:30", (-90).seconds.toSignedClockText())
        assertEquals("±0:00", Duration.ZERO.toSignedClockText())
    }
}
