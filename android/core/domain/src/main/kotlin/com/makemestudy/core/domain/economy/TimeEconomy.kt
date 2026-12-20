package com.makemestudy.core.domain.economy

import com.makemestudy.core.domain.quiz.SolveTimeEstimator
import com.makemestudy.core.model.LedgerEntry
import com.makemestudy.core.model.LedgerEntryType
import com.makemestudy.core.model.Question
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

    /**
     * 問題1問の報酬（正解したとき）。解く時間の目安 × [EconomyRules.rewardMultiplier] を10秒単位に丸める。
     * 例：目安20秒の問題 → 3分20秒
     */
    fun rewardOf(question: Question): Duration {
        val raw = SolveTimeEstimator.estimate(question) * rules.rewardMultiplier
        return raw.roundToTenSeconds().coerceAtLeast(rules.minimumReward)
    }

    /**
     * 問題に答えた報酬を受け取る。
     *
     * @param tier 回復メニューで選んだ量（家計簿の補足に書く）
     */
    fun reward(account: TimeAccount, tier: RecoveryTier, results: List<AnsweredQuestion>, at: Instant): Transition {
        val amount = rewardFor(results)
        val settled = settle(account, at)
        val note = "${tier.name} ${results.count { it.correct }}/${results.size}"
        return settled + earn(settled.account, amount, LedgerEntryType.QUIZ_REWARD, at, note)
    }

    /**
     * 答えた問題の報酬の合計。
     * - 正解：その問題の報酬（[rewardOf]）。リスニングで聞き直していれば、その分減る（[rewardAfterReplays]）
     * - 不正解：その問題の報酬の [EconomyRules.wrongAnswerPercent]%
     * - 連続正解のボーナス：[EconomyRules.streakBonusAfter] 問続けて正解したら、その次の問題から、
     *   まちがえるまで、正解した問題の報酬に [EconomyRules.streakBonusPercent]% を足す
     *
     * まちがえてもそれまでのボーナスは消えないので、「まちがえる前にやめる」ほうが得にはならない。
     * 結果は秒単位に四捨五入する。
     *
     * @param results 答えた順に並べる
     */
    fun rewardFor(results: List<AnsweredQuestion>): Duration {
        require(results.isNotEmpty()) { "答えた問題が1問もない" }
        var streak = 0
        var totalMs = 0L
        results.forEach { result ->
            val full = rewardOf(result.question).inWholeMilliseconds
            if (result.correct) {
                val reward = rewardAfterReplays(full, result.replays)
                totalMs += if (streak >= rules.streakBonusAfter) withStreakBonus(reward) else reward
                streak++
            } else {
                totalMs += full * rules.wrongAnswerPercent / 100
                streak = 0
            }
        }
        return totalMs.milliseconds.roundToWholeSeconds()
    }

    /** ここまでの結果（答えた順）の続きで、次の問題に連続正解のボーナスがつくか */
    fun hasStreakBonus(answered: List<AnsweredQuestion>): Boolean =
        answered.takeLastWhile { it.correct }.size >= rules.streakBonusAfter

    /** ここまでの結果の続きで、次に [question] に正解するともらえる時間（連続正解のボーナスを含む） */
    fun nextRewardOf(question: Question, answered: List<AnsweredQuestion>, replays: Int = 0): Duration {
        val reward = rewardAfterReplays(rewardOf(question).inWholeMilliseconds, replays)
        return (if (hasStreakBonus(answered)) withStreakBonus(reward) else reward).milliseconds.roundToWholeSeconds()
    }

    /** リスニングで、答える前に聞き直せる回数 */
    val maxReplays: Int get() = rules.maxReplays

    /** リスニングで1回聞き直すごとに減る報酬（%） */
    val replayPenaltyPercent: Int get() = rules.replayPenaltyPercent

    private fun rewardAfterReplays(rewardMs: Long, replays: Int): Long =
        rewardMs * (100 - rules.replayPenaltyPercent * replays.coerceIn(0, rules.maxReplays)) / 100

    private fun withStreakBonus(rewardMs: Long): Long = rewardMs + rewardMs * rules.streakBonusPercent / 100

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

    /**
     * 時間の監視がオフだった間の使用時間を差し引く（ズル対策）。
     * ふつうの使用（[spend]）は残高が0になった時点でブロックするが、監視がオフの間は止められなかったので、
     * 残高で足りない分は借金にする。
     */
    fun chargeUntracked(account: TimeAccount, amount: Duration, at: Instant, packageName: String): Transition {
        require(!amount.isNegative()) { "消費量はマイナスにならない: $amount" }

        val settled = settle(account, at)
        if (amount == Duration.ZERO) return settled
        val fromBalance = minOf(amount, settled.account.balance)
        val newDebt = (settled.account.debt + (amount - fromBalance)).coerceAtMost(rules.debtCeiling)
        val after = settled.account.copy(balance = settled.account.balance - fromBalance, debt = newDebt)
        val debtChange = newDebt - settled.account.debt
        return settled +
            Transition(
                after,
                listOf(entryOf(at, LedgerEntryType.UNTRACKED_USAGE, -fromBalance, debtChange, after, packageName)),
            )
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
