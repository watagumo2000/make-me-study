package com.makemestudy.guard.policy

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardPolicyTest {

    private val classifier = AppClassifier(
        ownPackage = "own",
        allowedPackages = setOf("dialer", "settings"),
        launcherPackages = setOf("launcher"),
    )
    private val inUse = DeviceState(interactive = true, locked = false)

    private fun fg(vararg packages: String) = ForegroundState(packages.firstOrNull(), packages.toList())

    // ---- 分類 ----

    @Test
    fun `アプリを分類する`() {
        assertEquals(AppCategory.OWN, classifier.categorize("own"))
        assertEquals(AppCategory.ALLOWED, classifier.categorize("dialer"))
        assertEquals(AppCategory.LAUNCHER, classifier.categorize("launcher"))
        assertEquals(AppCategory.TARGET, classifier.categorize("com.example.sns"))
    }

    // ---- 時間の消費 ----

    @Test
    fun `対象アプリを使っていると消費する`() {
        assertEquals("sns", GuardPolicy.consumingPackage(fg("sns"), inUse, classifier))
    }

    @Test
    fun `ホーム画面、除外アプリ、このアプリでは消費しない`() {
        assertNull(GuardPolicy.consumingPackage(fg("launcher"), inUse, classifier))
        assertNull(GuardPolicy.consumingPackage(fg("dialer"), inUse, classifier))
        assertNull(GuardPolicy.consumingPackage(fg("own"), inUse, classifier))
    }

    @Test
    fun `ホーム画面の上に小窓の動画が出ていれば消費する`() {
        assertEquals("video", GuardPolicy.consumingPackage(fg("launcher", "video"), inUse, classifier))
    }

    @Test
    fun `画面が消えているかロック中なら消費しない`() {
        assertNull(GuardPolicy.consumingPackage(fg("sns"), DeviceState(interactive = false, locked = true), classifier))
        assertNull(GuardPolicy.consumingPackage(fg("sns"), DeviceState(interactive = true, locked = true), classifier))
    }

    // ---- ブロック画面 ----

    private fun show(balance: Duration, fg: ForegroundState, device: DeviceState = inUse, quizOpen: Boolean = false) =
        GuardPolicy.shouldShowOverlay(balance, fg, device, classifier, quizOpen)

    @Test
    fun `残高があればブロックしない`() {
        assertFalse(show(1.minutes, fg("sns")))
    }

    @Test
    fun `残高0で対象アプリを使っているとブロックする`() {
        assertTrue(show(Duration.ZERO, fg("sns")))
    }

    @Test
    fun `残高0ならホーム画面に戻ってもブロックする（逃げ道なし）`() {
        assertTrue(show(Duration.ZERO, fg("launcher")))
    }

    @Test
    fun `残高0でも除外アプリとこのアプリは使える`() {
        assertFalse(show(Duration.ZERO, fg("dialer")))
        assertFalse(show(Duration.ZERO, fg("own")))
    }

    @Test
    fun `操作中のアプリがわからないときは、残高0ならブロックする`() {
        assertTrue(show(Duration.ZERO, ForegroundState.NONE))
    }

    @Test
    fun `ロック中はブロック画面を出さない`() {
        assertFalse(show(Duration.ZERO, fg("sns"), device = DeviceState(interactive = true, locked = true)))
    }

    @Test
    fun `問題を解いている途中は、残高が回復してもブロック画面を閉じない`() {
        assertTrue(show(3.minutes, fg("sns"), quizOpen = true))
    }
}
