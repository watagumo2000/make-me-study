package com.makemestudy.guard.policy

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * 寝落ちやつけっぱなしに気づくための見張り。
 *
 * 対象アプリで時間が減っているのに、画面に触らない時間が [DEFAULT_LIMIT] 続いたら、
 * 「まだ使っていますか？」と確認する（[asking]）。確認している間は、時間を減らさない。
 *
 * - 触らない時間は、対象アプリが見えている間だけ数える（除外アプリや問題を解いている間は数えない）
 * - 動画のように触らずに使うときは、確認画面で次の確認を先に延ばせる（[confirm]）。
 *   延ばした長さは、アプリを変えるか、画面を消すまで続く
 */
class IdleMonitor {
    private var idle = Duration.ZERO
    private var limit = DEFAULT_LIMIT
    private var currentPackage: String? = null

    /** 確認しているところ（時間を減らさない） */
    var asking = false
        private set

    /**
     * 時間を進める。
     *
     * @param consuming 時間を減らしているアプリ。減らしていなければ null
     * @return 確認画面を出すなら true
     */
    fun tick(consuming: String?, elapsed: Duration): Boolean {
        if (consuming != null) {
            if (consuming != currentPackage) limit = DEFAULT_LIMIT
            currentPackage = consuming
            if (!asking) idle += elapsed
        }
        asking = consuming != null && idle >= limit
        return asking
    }

    /** 画面が触られた。確認しているときは、ボタンで答えるまで待つ */
    fun onTouch() {
        if (!asking) idle = Duration.ZERO
    }

    /** 「使っている」と答えた。次は、触らない時間が [nextLimit] 続いたら確認する */
    fun confirm(nextLimit: Duration = DEFAULT_LIMIT) {
        idle = Duration.ZERO
        limit = nextLimit
        asking = false
    }

    /** 画面が消えた、またはロックされた */
    fun reset() {
        confirm()
        currentPackage = null
    }

    companion object {
        /** 触らない時間がこれだけ続いたら確認する */
        val DEFAULT_LIMIT: Duration = 5.minutes

        /** 「動画などを見ている」と答えたとき、次に確認するまでの長さ */
        val LONG_LIMIT: Duration = 30.minutes
    }
}
