package com.makemestudy.guard.policy

import com.makemestudy.guard.policy.ForegroundEvent.Type
import java.time.Instant
import kotlin.time.Duration.Companion.minutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UntrackedUsageTest {

    private val classifier = AppClassifier(
        ownPackage = "own",
        allowedPackages = setOf("dialer"),
        launcherPackages = setOf("launcher"),
    )
    private val base = Instant.parse("2026-12-11T10:00:00Z")

    /** [minute] 分後の出来事 */
    private fun at(minute: Long) = base.plusSeconds(minute * 60)

    private fun resumed(minute: Long, app: String, screen: String = "Main") =
        ForegroundEvent(at(minute), Type.APP_RESUMED, app, screen)

    private fun paused(minute: Long, app: String, screen: String = "Main") =
        ForegroundEvent(at(minute), Type.APP_PAUSED, app, screen)

    private fun calculate(vararg events: ForegroundEvent, from: Long = 0, to: Long = 60) =
        UntrackedUsage.calculate(events.toList(), at(from), at(to), classifier)

    @Test
    fun `対象アプリが前に出ていた時間を、アプリごとに足す`() {
        val usage = calculate(
            resumed(5, "sns"),
            paused(15, "sns"),
            resumed(15, "video"),
            paused(20, "video"),
            resumed(30, "sns"),
            paused(33, "sns"),
        )

        assertEquals(mapOf("sns" to 13.minutes, "video" to 5.minutes), usage)
    }

    @Test
    fun `除外アプリ・ホーム画面・このアプリは数えない`() {
        val usage = calculate(
            resumed(0, "dialer"),
            resumed(10, "launcher"),
            resumed(20, "own"),
            paused(30, "own"),
        )

        assertTrue(usage.isEmpty())
    }

    @Test
    fun `画面が消えたり、ロック画面が出たりしたら区切る`() {
        val usage = calculate(
            resumed(0, "sns"),
            ForegroundEvent(at(10), Type.SCREEN_OFF),
            resumed(40, "sns"),
            ForegroundEvent(at(45), Type.LOCKED),
        )

        assertEquals(mapOf("sns" to 15.minutes), usage)
    }

    @Test
    fun `監視がオフになる前から使っていた分と、オンに戻ったあとの分は数えない`() {
        // 9:50 から使い始め、10:00 に監視がオフ、10:20 にオンに戻った
        val usage = calculate(
            ForegroundEvent(base.minusSeconds(600), Type.APP_RESUMED, "sns", "Main"),
            to = 20,
        )

        assertEquals(mapOf("sns" to 20.minutes), usage)
    }

    @Test
    fun `同じアプリの中で画面が切り替わっても続けて数える`() {
        val usage = calculate(
            resumed(0, "sns", "Feed"),
            resumed(5, "sns", "Detail"),
            paused(5, "sns", "Feed"),
            paused(12, "sns", "Detail"),
        )

        assertEquals(mapOf("sns" to 12.minutes), usage)
    }

    @Test
    fun `電源が切れていた間は数えない`() {
        val usage = calculate(
            resumed(0, "sns"),
            ForegroundEvent(at(5), Type.SHUTDOWN),
            resumed(50, "video"),
        )

        assertEquals(mapOf("sns" to 5.minutes, "video" to 10.minutes), usage)
    }
}
