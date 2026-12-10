package com.makemestudy.core.domain.economy

import com.makemestudy.core.model.LedgerEntry
import com.makemestudy.core.model.LedgerEntryType
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.model.TimeAccount
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * 時間の経済の計算をすべて受け持つクラス。
 *
 * - 入力（口座と時刻）だけから結果が決まる純粋な計算で、DB や Android の機能には触らない
 * - 口座を書き換えず、新しい口座と家計簿の行を [Transition] として返す
 * - どの操作も、最初に [settle]（日の区切りの処理）を行ってから本来の処理をする。
 *   そのため呼び出す側は、日付の切り替わりを気にしなくてよい
 */
class TimeEconomy @Inject constructor(private val rules: EconomyRules) {

    /** 午前4時区切りの「論理上の日付」。例：12/10 の 03:59 は 12/9 として扱う */
    fun logicalDayOf(at: Instant): LocalDate = at.atZone(rules.zone)
        .toLocalDateTime()
        .minusSeconds(rules.dayStart.toSecondOfDay().toLong())
        .toLocalDate()

    /** 論理上の日付 [day] が始まる時刻（その日の午前4時） */
    fun startOf(day: LocalDate): Instant = day.atTime(rules.dayStart).atZone(rules.zone).toInstant()

    /**
     * 日の区切りの処理。前回から日をまたいでいたら、
     * またいだ日数ぶん借金に利子をつけ、1日ごとの記録（借入額・無料時間）をリセットする。
     *
     * 日付が戻った場合（タイムゾーンの変更など）は何もしない。
     */
    fun settle(account: TimeAccount, at: Instant): Transition {
        val today = logicalDayOf(at)
        if (!today.isAfter(account.logicalDay)) return Transition(account, emptyList())

        val days = ChronoUnit.DAYS.between(account.logicalDay, today)
        var debt = account.debt
        var day = 0L
        while (day < days && debt.isPositive() && debt < rules.debtCeiling) {
            debt = debt.increaseByPercentRoundingUp(rules.dailyInterestPercent).coerceAtMost(rules.debtCeiling)
            day++
        }

        val settled = account.copy(
            debt = debt,
            logicalDay = today,
            borrowedToday = Duration.ZERO,
            dailyGrantClaimed = false,
        )
        val entries = if (debt != account.debt) {
            listOf(entryOf(at, LedgerEntryType.INTEREST, Duration.ZERO, debt - account.debt, settled, "${day}日分"))
        } else {
            emptyList()
        }
        return Transition(settled, entries)
    }

    /** 毎朝の無料時間を受け取る。同じ日に2回目以降は何も起きない */
    fun claimDailyGrant(account: TimeAccount, at: Instant): Transition {
        val settled = settle(account, at)
        if (settled.account.dailyGrantClaimed) return settled

        val claimed = settled.account.copy(dailyGrantClaimed = true)
        return settled + earn(claimed, rules.dailyGrant, LedgerEntryType.DAILY_GRANT, at, note = null)
    }

    /** 問題に答えた報酬を受け取る */
    fun reward(
        account: TimeAccount,
        tier: RecoveryTier,
        correctCount: Int,
        questionCount: Int,
        at: Instant,
    ): Transition {
        val amount = rewardFor(tier, correctCount, questionCount)
        val settled = settle(account, at)
        val note = "${tier.name} $correctCount/$questionCount"
        return settled + earn(settled.account, amount, LedgerEntryType.QUIZ_REWARD, at, note)
    }

    /**
     * 報酬の計算。1問あたり = 基本報酬 ÷ 問題数。
     * 不正解の問題は1問あたりの [TierReward.wrongAnswerPercent]%、全問正解ならボーナスを足す。
     * 結果は秒単位に四捨五入する。
     */
    fun rewardFor(tier: RecoveryTier, correctCount: Int, questionCount: Int): Duration {
        require(questionCount > 0) { "問題数は1以上: $questionCount" }
        require(correctCount in 0..questionCount) { "正解数が範囲外: $correctCount/$questionCount" }

        val reward = rules.rewards.getValue(tier)
        val perQuestionMs = reward.base.inWholeMilliseconds / questionCount
        val wrongCount = questionCount - correctCount
        var totalMs = perQuestionMs * correctCount + perQuestionMs * reward.wrongAnswerPercent / 100 * wrongCount
        if (correctCount == questionCount) totalMs += reward.perfectBonus.inWholeMilliseconds
        return totalMs.milliseconds.roundToWholeSeconds()
    }

    /**
     * アプリを使って時間を消費する。残高より多くは減らない（足りない分は無視する）。
     *
     * @param packageName 使っていたアプリ。統計に使う
     */
    fun spend(account: TimeAccount, amount: Duration, at: Instant, packageName: String): Transition {
        require(!amount.isNegative()) { "消費量はマイナスにならない: $amount" }

        val settled = settle(account, at)
        val consumed = minOf(amount, settled.account.balance)
        if (consumed == Duration.ZERO) return settled

        val after = settled.account.copy(balance = settled.account.balance - consumed)
        return settled +
            Transition(after, listOf(entryOf(at, LedgerEntryType.USAGE, -consumed, Duration.ZERO, after, packageName)))
    }

    /** 1回に借りられる量の選択肢 */
    val borrowOptions: List<Duration> get() = rules.borrowOptions

    /** 日の区切りをまたぐたびにつく利子（%） */
    val dailyInterestPercent: Int get() = rules.dailyInterestPercent

    /** [amount] 借りたときに増える借金（利子込み）。例：10分 → 13分 */
    fun loanDebtFor(amount: Duration): Duration = amount.increaseByPercentRoundingUp(rules.loanFeePercent)

    /** 今日あと何分借りられるか */
    fun borrowableToday(account: TimeAccount, at: Instant): Duration {
        val settled = settle(account, at).account
        return (rules.dailyBorrowLimit - settled.borrowedToday).coerceAtLeast(Duration.ZERO)
    }

    /**
     * 緊急借入。借りた量がそのまま残高に入り、利子をつけた量が借金になる。
     * 例：10分借りる → 残高 +10分、借金 +13分
     */
    fun borrow(account: TimeAccount, amount: Duration, at: Instant): BorrowResult {
        val settled = settle(account, at)
        val remaining = (rules.dailyBorrowLimit - settled.account.borrowedToday).coerceAtLeast(Duration.ZERO)

        if (amount !in rules.borrowOptions) {
            return BorrowResult.Rejected(settled, BorrowResult.Reason.INVALID_AMOUNT, remaining)
        }
        if (amount > remaining) {
            return BorrowResult.Rejected(settled, BorrowResult.Reason.DAILY_LIMIT_EXCEEDED, remaining)
        }

        val before = settled.account
        val debtAdded = loanDebtFor(amount)
        val newDebt = (before.debt + debtAdded).coerceAtMost(rules.debtCeiling)
        val after = before.copy(
            balance = before.balance + amount,
            debt = newDebt,
            borrowedToday = before.borrowedToday + amount,
        )
        val entry = entryOf(at, LedgerEntryType.LOAN, amount, newDebt - before.debt, after, note = null)
        return BorrowResult.Success(settled + Transition(after, listOf(entry)))
    }

    /** 稼いだ時間を口座に入れる。借金があれば、先に返済へ回す */
    private fun earn(
        account: TimeAccount,
        amount: Duration,
        type: LedgerEntryType,
        at: Instant,
        note: String?,
    ): Transition {
        val repayment = minOf(amount, account.debt)
        val after = account.copy(
            balance = account.balance + amount - repayment,
            debt = account.debt - repayment,
        )
        return Transition(after, listOf(entryOf(at, type, amount - repayment, -repayment, after, note)))
    }

    private fun entryOf(
        at: Instant,
        type: LedgerEntryType,
        balanceChange: Duration,
        debtChange: Duration,
        after: TimeAccount,
        note: String?,
    ) = LedgerEntry(
        at = at,
        type = type,
        balanceChange = balanceChange,
        debtChange = debtChange,
        balanceAfter = after.balance,
        debtAfter = after.debt,
        note = note,
    )
}

/** 操作の結果。新しい口座と、家計簿に追記する行 */
data class Transition(val account: TimeAccount, val entries: List<LedgerEntry>) {
    /** 2つの操作をつなげる（後の操作の口座を採用し、行は順に並べる） */
    operator fun plus(next: Transition): Transition = Transition(next.account, entries + next.entries)
}

/** 緊急借入の結果 */
sealed interface BorrowResult {
    /** 失敗した場合も、日の区切りの処理（利子など）の結果は入っているので保存する */
    val transition: Transition

    data class Success(override val transition: Transition) : BorrowResult

    data class Rejected(override val transition: Transition, val reason: Reason, val remainingToday: Duration) :
        BorrowResult

    enum class Reason {
        /** 選択肢にない量を借りようとした */
        INVALID_AMOUNT,

        /** 1日の上限を超える */
        DAILY_LIMIT_EXCEEDED,
    }
}
