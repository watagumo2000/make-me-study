package com.makemestudy.core.domain.economy

import com.makemestudy.core.model.LedgerEntryType
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.model.TimeAccount
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeEconomyTest {

    private val zone = ZoneId.of("Asia/Tokyo")
    private val economy = TimeEconomy(EconomyRules(zone = zone))

    /** 日本時間の日時を Instant にする */
    private fun jst(text: String): Instant = LocalDateTime.parse(text).atZone(zone).toInstant()

    private val day1 = LocalDate.parse("2026-12-10")
    private val morning = jst("2026-12-10T08:00")

    private fun account(
        balance: Duration = Duration.ZERO,
        debt: Duration = Duration.ZERO,
        day: LocalDate = day1,
        borrowedToday: Duration = Duration.ZERO,
        dailyGrantClaimed: Boolean = true,
    ) = TimeAccount(balance, debt, day, borrowedToday, dailyGrantClaimed)

    // ---- 論理上の日付 ----

    @Test
    fun `午前4時より前は前の日として扱う`() {
        assertEquals(LocalDate.parse("2026-12-09"), economy.logicalDayOf(jst("2026-12-10T03:59:59")))
        assertEquals(LocalDate.parse("2026-12-10"), economy.logicalDayOf(jst("2026-12-10T04:00")))
        assertEquals(LocalDate.parse("2026-12-10"), economy.logicalDayOf(jst("2026-12-10T23:59")))
        assertEquals(LocalDate.parse("2026-12-10"), economy.logicalDayOf(jst("2026-12-11T01:00")))
    }

    // ---- 毎朝の無料時間 ----

    @Test
    fun `無料時間は1日1回だけ受け取れる`() {
        val start = account(dailyGrantClaimed = false)

        val first = economy.claimDailyGrant(start, morning)
        assertEquals(10.minutes, first.account.balance)
        assertTrue(first.account.dailyGrantClaimed)
        assertEquals(listOf(LedgerEntryType.DAILY_GRANT), first.entries.map { it.type })

        val second = economy.claimDailyGrant(first.account, jst("2026-12-10T12:00"))
        assertEquals(10.minutes, second.account.balance)
        assertTrue(second.entries.isEmpty())
    }

    @Test
    fun `日の区切りを過ぎると無料時間をまた受け取れる`() {
        val claimed = account(balance = 10.minutes, dailyGrantClaimed = true)

        val beforeBoundary = economy.claimDailyGrant(claimed, jst("2026-12-11T03:59"))
        assertEquals(10.minutes, beforeBoundary.account.balance)

        val afterBoundary = economy.claimDailyGrant(claimed, jst("2026-12-11T04:00"))
        assertEquals(20.minutes, afterBoundary.account.balance)
    }

    @Test
    fun `借金があると無料時間も先に返済に回る`() {
        val start = account(debt = 13.minutes, dailyGrantClaimed = false)

        val result = economy.claimDailyGrant(start, morning)

        assertEquals(Duration.ZERO, result.account.balance)
        assertEquals(3.minutes, result.account.debt)
        val entry = result.entries.single()
        assertEquals(Duration.ZERO, entry.balanceChange)
        assertEquals((-10).minutes, entry.debtChange)
    }

    // ---- 報酬 ----

    @Test
    fun `小回復は正解で3分、不正解で36秒`() {
        assertEquals(3.minutes, economy.rewardFor(RecoveryTier.SMALL, correctCount = 1, questionCount = 1))
        assertEquals(36.seconds, economy.rewardFor(RecoveryTier.SMALL, correctCount = 0, questionCount = 1))
    }

    @Test
    fun `中回復は5問全問正解でボーナス込み20分`() {
        assertEquals(20.minutes, economy.rewardFor(RecoveryTier.MEDIUM, correctCount = 5, questionCount = 5))
    }

    @Test
    fun `中回復は5問中3問正解だと、正解3問ぶんと不正解2問ぶんでボーナスなし`() {
        // 3分 × 3 + 36秒 × 2 = 10分12秒
        assertEquals(
            10.minutes + 12.seconds,
            economy.rewardFor(RecoveryTier.MEDIUM, correctCount = 3, questionCount = 5),
        )
    }

    @Test
    fun `大回復は全問正解で60分`() {
        assertEquals(60.minutes, economy.rewardFor(RecoveryTier.LARGE, correctCount = 4, questionCount = 4))
    }

    @Test
    fun `報酬は割り切れなくても秒単位になる`() {
        // 15分 ÷ 7問 = 128.571...秒。1問正解なら 129秒（四捨五入）
        val reward = economy.rewardFor(RecoveryTier.MEDIUM, correctCount = 1, questionCount = 7)
        assertEquals(0L, reward.inWholeMilliseconds % 1000)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `正解数が問題数を超えたらエラー`() {
        economy.rewardFor(RecoveryTier.SMALL, correctCount = 2, questionCount = 1)
    }

    @Test
    fun `借金がなければ報酬はそのまま残高に入る`() {
        val result = economy.reward(account(balance = 1.minutes), RecoveryTier.SMALL, 1, 1, morning)

        assertEquals(4.minutes, result.account.balance)
        val entry = result.entries.single()
        assertEquals(LedgerEntryType.QUIZ_REWARD, entry.type)
        assertEquals(3.minutes, entry.balanceChange)
        assertEquals(Duration.ZERO, entry.debtChange)
        assertEquals("SMALL 1/1", entry.note)
    }

    @Test
    fun `報酬より借金が多ければ全額が返済に回る`() {
        val result = economy.reward(account(debt = 5.minutes), RecoveryTier.SMALL, 1, 1, morning)

        assertEquals(Duration.ZERO, result.account.balance)
        assertEquals(2.minutes, result.account.debt)
        assertTrue(result.account.isBlocked)
    }

    @Test
    fun `借金を返し終えた残りは残高に入る`() {
        val result = economy.reward(account(debt = 1.minutes), RecoveryTier.SMALL, 1, 1, morning)

        assertEquals(2.minutes, result.account.balance)
        assertEquals(Duration.ZERO, result.account.debt)
        assertFalse(result.account.hasDebt)
    }

    // ---- 消費 ----

    @Test
    fun `使った分だけ残高が減る`() {
        val result = economy.spend(account(balance = 5.minutes), 90.seconds, morning, "com.example.sns")

        assertEquals(3.minutes + 30.seconds, result.account.balance)
        val entry = result.entries.single()
        assertEquals(LedgerEntryType.USAGE, entry.type)
        assertEquals((-90).seconds, entry.balanceChange)
        assertEquals("com.example.sns", entry.note)
    }

    @Test
    fun `残高より多く使っても0で止まりブロックされる`() {
        val result = economy.spend(account(balance = 30.seconds), 1.minutes, morning, "com.example.sns")

        assertEquals(Duration.ZERO, result.account.balance)
        assertTrue(result.account.isBlocked)
        assertEquals((-30).seconds, result.entries.single().balanceChange)
    }

    @Test
    fun `残高0のときに消費しても記録は増えない`() {
        val result = economy.spend(account(balance = Duration.ZERO), 10.seconds, morning, "com.example.sns")

        assertTrue(result.entries.isEmpty())
    }

    // ---- 緊急借入 ----

    @Test
    fun `10分借りると残高は10分、借金は利子込みで13分増える`() {
        val result = economy.borrow(account(), 10.minutes, morning)

        result as BorrowResult.Success
        val after = result.transition.account
        assertEquals(10.minutes, after.balance)
        assertEquals(13.minutes, after.debt)
        assertEquals(10.minutes, after.borrowedToday)
        val entry = result.transition.entries.single()
        assertEquals(LedgerEntryType.LOAN, entry.type)
        assertEquals(10.minutes, entry.balanceChange)
        assertEquals(13.minutes, entry.debtChange)
    }

    @Test
    fun `借りたときに増える借金を前もって計算できる`() {
        assertEquals(listOf(5.minutes, 10.minutes, 15.minutes), economy.borrowOptions)
        assertEquals(6.minutes + 30.seconds, economy.loanDebtFor(5.minutes))
        assertEquals(19.minutes + 30.seconds, economy.loanDebtFor(15.minutes))
    }

    @Test
    fun `1日の借入は元本で60分まで`() {
        var current = account()
        repeat(4) {
            val result = economy.borrow(current, 15.minutes, morning)
            assertTrue(result is BorrowResult.Success)
            current = result.transition.account
        }
        assertEquals(60.minutes, current.borrowedToday)
        assertEquals(Duration.ZERO, economy.borrowableToday(current, morning))

        val rejected = economy.borrow(current, 5.minutes, morning)
        rejected as BorrowResult.Rejected
        assertEquals(BorrowResult.Reason.DAILY_LIMIT_EXCEEDED, rejected.reason)
        assertEquals(Duration.ZERO, rejected.remainingToday)
        assertEquals(current, rejected.transition.account)
    }

    @Test
    fun `上限の残りより多くは借りられない`() {
        val result = economy.borrow(account(borrowedToday = 50.minutes), 15.minutes, morning)

        result as BorrowResult.Rejected
        assertEquals(BorrowResult.Reason.DAILY_LIMIT_EXCEEDED, result.reason)
        assertEquals(10.minutes, result.remainingToday)
    }

    @Test
    fun `選択肢にない量は借りられない`() {
        val result = economy.borrow(account(), 7.minutes, morning)

        result as BorrowResult.Rejected
        assertEquals(BorrowResult.Reason.INVALID_AMOUNT, result.reason)
    }

    @Test
    fun `日の区切りを過ぎると借入枠が戻る`() {
        val exhausted = account(borrowedToday = 60.minutes)

        assertEquals(60.minutes, economy.borrowableToday(exhausted, jst("2026-12-11T04:00")))
    }

    // ---- 日の区切りと利子 ----

    @Test
    fun `同じ日のうちは何も起きない`() {
        val start = account(balance = 5.minutes, debt = 13.minutes, borrowedToday = 10.minutes)

        val result = economy.settle(start, jst("2026-12-11T03:59"))

        assertEquals(start, result.account)
        assertTrue(result.entries.isEmpty())
    }

    @Test
    fun `日をまたぐと借金に10パーセントの利子がつく`() {
        val start = account(debt = 13.minutes)

        val result = economy.settle(start, jst("2026-12-11T04:00"))

        // 780秒 × 110% = 858秒 = 14分18秒
        assertEquals(14.minutes + 18.seconds, result.account.debt)
        val entry = result.entries.single()
        assertEquals(LedgerEntryType.INTEREST, entry.type)
        assertEquals(78.seconds, entry.debtChange)
        assertEquals("1日分", entry.note)
    }

    @Test
    fun `何日もまたぐと利子は複利でつく`() {
        val start = account(debt = 13.minutes)

        val result = economy.settle(start, jst("2026-12-12T09:00"))

        // 780秒 → 858秒 → 943.8秒を切り上げて 944秒
        assertEquals(944.seconds, result.account.debt)
        assertEquals("2日分", result.entries.single().note)
    }

    @Test
    fun `日をまたぐと1日ごとの記録がリセットされる`() {
        val start = account(borrowedToday = 30.minutes, dailyGrantClaimed = true)

        val result = economy.settle(start, jst("2026-12-11T04:00")).account

        assertEquals(LocalDate.parse("2026-12-11"), result.logicalDay)
        assertEquals(Duration.ZERO, result.borrowedToday)
        assertFalse(result.dailyGrantClaimed)
    }

    @Test
    fun `借金がなければ日をまたいでも利子の記録は増えない`() {
        val result = economy.settle(account(balance = 5.minutes), jst("2026-12-11T04:00"))

        assertTrue(result.entries.isEmpty())
        assertEquals(5.minutes, result.account.balance)
    }

    @Test
    fun `日付が戻っても何も起きない`() {
        val start = account(debt = 13.minutes)

        val result = economy.settle(start, jst("2026-12-09T12:00"))

        assertEquals(start, result.account)
    }

    @Test
    fun `長いあいだ放置しても借金は上限で止まる`() {
        val start = account(debt = 60.minutes)

        val result = economy.settle(start, jst("2030-01-01T12:00"))

        assertEquals(999.hours, result.account.debt)
    }

    @Test
    fun `日をまたいだあとの操作は、先に利子がついてから行われる`() {
        val start = account(debt = 10.minutes)

        // 翌日に小回復：先に利子で 11分になり、そこから 3分返済
        val result = economy.reward(start, RecoveryTier.SMALL, 1, 1, jst("2026-12-11T08:00"))

        assertEquals(listOf(LedgerEntryType.INTEREST, LedgerEntryType.QUIZ_REWARD), result.entries.map { it.type })
        assertEquals(8.minutes, result.account.debt)
    }

    // ---- 家計簿の整合性 ----

    @Test
    fun `家計簿の各行の変化量を合計すると、最初と最後の口座の差になる`() {
        var current = account(dailyGrantClaimed = false)
        val entries = buildList {
            fun apply(t: Transition) {
                addAll(t.entries)
                current = t.account
            }
            apply(economy.claimDailyGrant(current, jst("2026-12-10T07:00")))
            apply(economy.spend(current, 10.minutes, jst("2026-12-10T07:30"), "a"))
            apply(economy.borrow(current, 15.minutes, jst("2026-12-10T08:00")).transition)
            apply(economy.spend(current, 12.minutes, jst("2026-12-10T09:00"), "b"))
            apply(economy.reward(current, RecoveryTier.MEDIUM, 4, 5, jst("2026-12-11T08:00")))
            apply(economy.claimDailyGrant(current, jst("2026-12-11T08:01")))
            apply(economy.reward(current, RecoveryTier.LARGE, 3, 3, jst("2026-12-11T09:00")))
        }

        assertEquals(current.balance, entries.fold(Duration.ZERO) { sum, e -> sum + e.balanceChange })
        assertEquals(current.debt, entries.fold(Duration.ZERO) { sum, e -> sum + e.debtChange })
        assertEquals(current.balance, entries.last().balanceAfter)
        assertEquals(current.debt, entries.last().debtAfter)
    }
}
