package com.makemestudy.core.domain.economy

import com.makemestudy.core.model.RecoveryTier
import java.time.LocalTime
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * 時間の経済のルール（数値）。調整しやすいよう、すべてここに集めておく。
 *
 * 割合は浮動小数点の誤差を避けるため、パーセントの整数で持つ
 * （600秒 × 1.1 が 660.0000000000001 になって 661秒に切り上がる、といった事故を防ぐ）。
 */
data class EconomyRules(
    /** 日付の判定に使うタイムゾーン */
    val zone: ZoneId,
    /** 1日の区切りの時刻。この時刻より前は「前の日」として扱う */
    val dayStart: LocalTime = LocalTime.of(4, 0),
    /** 毎朝の無料時間 */
    val dailyGrant: Duration = 10.minutes,
    /** 1日に借りられる元本の上限 */
    val dailyBorrowLimit: Duration = 60.minutes,
    /** 1回に借りられる量の選択肢 */
    val borrowOptions: List<Duration> = listOf(5.minutes, 10.minutes, 15.minutes),
    /** 借りた時点でつく利子（%） */
    val loanFeePercent: Int = 30,
    /** 日の区切りをまたぐたびに、残っている借金につく利子（%、複利） */
    val dailyInterestPercent: Int = 10,
    /** 借金がふくらみすぎて計算があふれないための上限（ルールというより安全装置） */
    val debtCeiling: Duration = 999.hours,
    /** 回復の種類ごとの報酬 */
    val rewards: Map<RecoveryTier, TierReward> = DEFAULT_REWARDS,
) {
    init {
        require(loanFeePercent >= 0 && dailyInterestPercent >= 0)
        require(borrowOptions.all { it.isPositive() && it <= dailyBorrowLimit })
        require(RecoveryTier.entries.all { it in rewards }) { "すべての回復の種類に報酬を設定する" }
    }

    companion object {
        val DEFAULT_REWARDS: Map<RecoveryTier, TierReward> = mapOf(
            // 1問：正解 3分、不正解 36秒
            RecoveryTier.SMALL to TierReward(base = 3.minutes),
            // 5問なら：1問 3分、全問正解で +5分（最大 20分）
            RecoveryTier.MEDIUM to TierReward(base = 15.minutes, perfectBonus = 5.minutes),
            // 最大 60分
            RecoveryTier.LARGE to TierReward(base = 50.minutes, perfectBonus = 10.minutes),
        )
    }
}

/**
 * 回復1回ぶんの報酬。
 *
 * @property base 全問正解したときの基本報酬。問題数で割ったものが1問あたりの報酬になる
 * @property perfectBonus 全問正解したときに追加でもらえる時間
 * @property wrongAnswerPercent 不正解の問題でもらえる量（1問あたりの報酬に対する%）
 */
data class TierReward(
    val base: Duration,
    val perfectBonus: Duration = Duration.ZERO,
    val wrongAnswerPercent: Int = 20,
) {
    init {
        require(base.isPositive())
        require(!perfectBonus.isNegative())
        require(wrongAnswerPercent in 0..100)
    }
}
