package com.makemestudy.core.model

import java.time.LocalDate
import kotlin.time.Duration

/**
 * スマホを使うための「時間の口座」。
 *
 * @property balance 使える時間の残高。0 になるとブロックされる
 * @property debt 緊急借入で生まれた借金（利子込み）。稼いだ時間はまずここの返済に回る
 * @property logicalDay この口座が最後に締められた「論理上の日付」（午前4時区切り）
 * @property borrowedToday [logicalDay] に借りた元本の合計。1日の借入上限の判定に使う
 * @property dailyGrantClaimed [logicalDay] の無料時間をもう受け取ったか
 */
data class TimeAccount(
    val balance: Duration,
    val debt: Duration,
    val logicalDay: LocalDate,
    val borrowedToday: Duration,
    val dailyGrantClaimed: Boolean,
) {
    init {
        require(!balance.isNegative()) { "残高はマイナスにならない: $balance" }
        require(!debt.isNegative()) { "借金はマイナスにならない: $debt" }
        require(!borrowedToday.isNegative()) { "借入額はマイナスにならない: $borrowedToday" }
    }

    /** 残高が 0 ならスマホの利用はブロックされる */
    val isBlocked: Boolean get() = balance == Duration.ZERO

    val hasDebt: Boolean get() = debt > Duration.ZERO

    companion object {
        /** アプリを初めて使うときの口座。無料時間は最初のロック解除で受け取る */
        fun initial(logicalDay: LocalDate): TimeAccount = TimeAccount(
            balance = Duration.ZERO,
            debt = Duration.ZERO,
            logicalDay = logicalDay,
            borrowedToday = Duration.ZERO,
            dailyGrantClaimed = false,
        )
    }
}
