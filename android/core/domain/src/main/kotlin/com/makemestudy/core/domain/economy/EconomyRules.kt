package com.makemestudy.core.domain.economy

import java.time.LocalTime
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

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
    /** 報酬は、解く時間の目安の何倍か。10なら「20秒の問題 → 3分20秒」 */
    val rewardMultiplier: Int = 10,
    /** 報酬の最小値。1問でもこれだけはもらえる */
    val minimumReward: Duration = 30.seconds,
    /** 不正解の問題でもらえる量（その問題の報酬に対する%） */
    val wrongAnswerPercent: Int = 20,
    /** 連続正解のボーナス（その問題の報酬に対する%） */
    val streakBonusPercent: Int = 20,
    /** 何問続けて正解したら、その次の問題からボーナスがつくか */
    val streakBonusAfter: Int = 3,
    /** リスニングで、答える前に聞き直せる回数（本番は1回しか聞けない） */
    val maxReplays: Int = 2,
    /** リスニングで1回聞き直すごとに減る報酬（その問題の報酬に対する%） */
    val replayPenaltyPercent: Int = 20,
) {
    init {
        require(loanFeePercent >= 0 && dailyInterestPercent >= 0)
        require(borrowOptions.all { it.isPositive() && it <= dailyBorrowLimit })
        require(rewardMultiplier > 0 && minimumReward.isPositive())
        require(maxReplays >= 0 && maxReplays * replayPenaltyPercent in 0..100)
        require(wrongAnswerPercent in 0..100 && streakBonusPercent >= 0 && streakBonusAfter > 0)
    }
}
