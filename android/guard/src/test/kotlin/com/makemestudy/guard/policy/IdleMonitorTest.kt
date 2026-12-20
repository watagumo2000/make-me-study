package com.makemestudy.guard.policy

import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IdleMonitorTest {

    private val monitor = IdleMonitor()

    /** 触らずに [minutes] 分たつ（1秒ごとに進める） */
    private fun idleFor(minutes: Int, app: String? = "video"): Boolean {
        repeat(minutes * 60) { monitor.tick(app, 1.seconds) }
        return monitor.asking
    }

    @Test
    fun `対象アプリで5分間触らないと確認する`() {
        assertFalse(idleFor(4))
        assertTrue(idleFor(1))
        // 答えるまで、ずっと確認したまま
        assertTrue(idleFor(60))
    }

    @Test
    fun `触るたびに数え直す`() {
        idleFor(4)
        monitor.onTouch()
        assertFalse(idleFor(4))
        assertTrue(idleFor(1))
    }

    @Test
    fun `時間が減っていない間は数えない`() {
        idleFor(4)
        assertFalse(idleFor(60, app = null))
        assertTrue(idleFor(1))
    }

    @Test
    fun `確認しているときは、触っただけでは消えず、答えると消える`() {
        idleFor(5)
        monitor.onTouch()
        assertTrue(monitor.tick("video", 1.seconds))

        monitor.confirm()
        assertFalse(monitor.tick("video", 1.seconds))
        assertTrue(idleFor(5))
    }

    @Test
    fun `確認中にホーム画面などに移ったら確認をやめ、触れば数え直す`() {
        idleFor(5)
        assertFalse(monitor.tick(null, 1.seconds))
        monitor.onTouch()
        assertFalse(idleFor(4))
    }

    @Test
    fun `動画を見ていると答えると、次は30分後に確認する。途中で触っても30分のまま`() {
        idleFor(5)
        monitor.confirm(IdleMonitor.LONG_LIMIT)
        idleFor(10)
        monitor.onTouch()

        assertFalse(idleFor(29))
        assertTrue(idleFor(1))
    }

    @Test
    fun `延ばした確認は、アプリを変えるか画面を消すと、5分に戻る`() {
        monitor.confirm(IdleMonitor.LONG_LIMIT)
        assertTrue(idleFor(5, app = "game"))

        monitor.confirm(IdleMonitor.LONG_LIMIT)
        monitor.reset()
        assertTrue(idleFor(5, app = "game"))
    }

    @Test
    fun `画面が消えたら確認をやめる`() {
        idleFor(5)
        monitor.reset()
        assertFalse(monitor.asking)
        assertFalse(monitor.tick("video", 1.minutes))
    }
}
