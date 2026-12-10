package com.makemestudy.guard.policy

import kotlin.time.Duration

/** 画面の状態 */
data class DeviceState(
    /** 画面がついているか */
    val interactive: Boolean,
    /** ロック画面が出ているか */
    val locked: Boolean,
) {
    /** 画面がついていて、ロックも解除されている（＝スマホを使っている） */
    val inUse: Boolean get() = interactive && !locked
}

/**
 * 画面に見えているアプリの状態。
 *
 * @property focusedPackage いま操作しているアプリ
 * @property visiblePackages 画面に見えているアプリすべて（操作中のアプリが先頭。小窓の動画なども含む）
 */
data class ForegroundState(val focusedPackage: String?, val visiblePackages: List<String>) {
    companion object {
        val NONE = ForegroundState(focusedPackage = null, visiblePackages = emptyList())
    }
}

/** 時間の監視のルール（何を数えるか、いつブロックするか） */
object GuardPolicy {

    /**
     * 時間を消費させるアプリ。なければ null。
     * 操作中のアプリが除外アプリでも、小窓で対象アプリ（動画など）が見えていれば消費する。
     */
    fun consumingPackage(foreground: ForegroundState, device: DeviceState, classifier: AppClassifier): String? {
        if (!device.inUse) return null
        return foreground.visiblePackages.firstOrNull { classifier.categorize(it) == AppCategory.TARGET }
    }

    /**
     * ブロック画面を出すか。
     *
     * @param quizOpen ブロック画面の中で問題を解いている途中なら true（解き終わるまで閉じない）
     */
    fun shouldShowOverlay(
        balance: Duration,
        foreground: ForegroundState,
        device: DeviceState,
        classifier: AppClassifier,
        quizOpen: Boolean,
    ): Boolean {
        if (!device.inUse) return false
        if (quizOpen) return true
        if (balance > Duration.ZERO) return false
        val focused = foreground.focusedPackage ?: return true
        return when (classifier.categorize(focused)) {
            AppCategory.OWN, AppCategory.ALLOWED -> false
            AppCategory.LAUNCHER, AppCategory.TARGET -> true
        }
    }
}
