package com.makemestudy.core.domain.economy

import com.makemestudy.core.model.LedgerEntryType
import com.makemestudy.core.model.Passage
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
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

    private fun vocabulary(level: Int = 1, id: String = "v") = Question(
        id = id,
        type = QuestionType.VOCABULARY_EN_JA,
        level = level,
        prompt = "schedule",
        choices = listOf("予定", "給料", "建物", "天気"),
        answerIndex = 0,
        explanation = "",
    )

    /** 問題文が10語の短文穴埋め：目安 8秒 + 10秒 = 18秒 → 報酬 3分 */
    private val threeMinuteQuestion = Question(
        id = "s",
        type = QuestionType.SENTENCE_COMPLETION,
        level = 1,
        prompt = "She _____ to school by bus every day with Tom.",
        choices = listOf("goes", "go", "going", "gone"),
        answerIndex = 0,
        explanation = "",
    )

    private fun reading(questionCount: Int, words: Int, level: Int = 1): List<Question> {
        val passage = Passage("p", level, "Email", List(words) { "word" }.joinToString(" "), questionCount)
        return List(questionCount) { i ->
            Question(
                id = "p-$i",
                type = QuestionType.READING_COMPREHENSION,
                level = level,
                prompt = "What is the purpose?",
                choices = listOf("a", "b", "c", "d"),
                answerIndex = 0,
                explanation = "",
                passage = passage,
            )
        }
    }

    @Test
    fun `リスニングは、聞き直すたびに正解の報酬が減り、不正解の報酬は変わらない`() {
        val question = vocabulary().copy(
            type = QuestionType.LISTENING_RESPONSE,
            prompt = "Where is the meeting room?",
            choices = listOf("On the third floor.", "At ten o'clock now.", "Yes, I met him."),
        )
        val full = economy.rewardOf(question)
        fun reward(correct: Boolean, replays: Int) =
            economy.rewardFor(listOf(AnsweredQuestion(question, correct, replays)))

        assertEquals(full, reward(correct = true, replays = 0))
        assertEquals(full * 0.8, reward(correct = true, replays = 1))
        assertEquals(full * 0.6, reward(correct = true, replays = 2))
        assertEquals(reward(correct = false, replays = 0), reward(correct = false, replays = 2))
        assertEquals(full * 0.8, economy.nextRewardOf(question, emptyList(), replays = 1))
    }

    private fun correct(vararg questions: Question) = questions.map { AnsweredQuestion(it, correct = true) }

    private val smallWin = correct(threeMinuteQuestion)

    @Test
    fun `報酬は解く時間の目安の10倍。単語は目安12秒で2分、短文穴埋めは語数で決まる`() {
        assertEquals(2.minutes, economy.rewardOf(vocabulary()))
        assertEquals(3.minutes, economy.rewardOf(threeMinuteQuestion))
    }

    @Test
    fun `レベルが高いほど時間を長く見積もる`() {
        // 12秒 × 1.15 = 13.8秒 → 138秒 → 10秒単位で 2分20秒
        assertEquals(2.minutes + 20.seconds, economy.rewardOf(vocabulary(level = 2)))
    }

    @Test
    fun `長文の設問は、本文を読む時間を設問の数で分けて足す`() {
        // 100語 × 0.6秒 = 60秒 ÷ 4問 = 15秒、設問を解く30秒と合わせて 45秒 → 7分30秒
        val questions = reading(questionCount = 4, words = 100)

        assertEquals(7.minutes + 30.seconds, economy.rewardOf(questions.first()))
    }

    @Test
    fun `不正解はその問題の報酬の2割`() {
        assertEquals(24.seconds, economy.rewardFor(listOf(AnsweredQuestion(vocabulary(), correct = false))))
    }

    @Test
    fun `3問続けて正解すると、4問目から2割のボーナス`() {
        val three = List(3) { AnsweredQuestion(vocabulary(id = "a$it"), correct = true) }
        assertEquals(6.minutes, economy.rewardFor(three))

        // 2分 × 3 + 2分24秒 × 2
        val five = three + List(2) { AnsweredQuestion(vocabulary(id = "b$it"), correct = true) }
        assertEquals(10.minutes + 48.seconds, economy.rewardFor(five))
    }

    @Test
    fun `まちがえてもそれまでのボーナスは残り、また3問続けて正解するとつく`() {
        fun answers(vararg correct: Boolean) =
            correct.mapIndexed { i, c -> AnsweredQuestion(vocabulary(id = "q$i"), correct = c) }

        val untilMiss = answers(true, true, true, true, false)
        // 2分 × 3 + 2分24秒 + 24秒
        assertEquals(8.minutes + 48.seconds, economy.rewardFor(untilMiss))
        assertFalse(economy.hasStreakBonus(untilMiss))

        val again = answers(true, true, true, true, false, true, true, true)
        assertEquals(14.minutes + 48.seconds, economy.rewardFor(again))
        assertTrue(economy.hasStreakBonus(again))
    }

    @Test
    fun `次の問題でもらえる時間は、実際に増える時間と同じ`() {
        val answered = mutableListOf<AnsweredQuestion>()
        repeat(6) { i ->
            val question = if (i % 2 == 0) vocabulary(level = 2, id = "q$i") else threeMinuteQuestion
            val before = if (answered.isEmpty()) Duration.ZERO else economy.rewardFor(answered)
            val shown = economy.nextRewardOf(question, answered)
            answered += AnsweredQuestion(question, correct = true)
            assertEquals(shown, economy.rewardFor(answered) - before)
        }
    }

    @Test
    fun `続けて正解した数が3問に届かなければボーナスはつかない`() {
        assertEquals(4.minutes, economy.rewardFor(correct(vocabulary(id = "a"), vocabulary(id = "b"))))

        val oneWrong = correct(vocabulary(id = "a"), vocabulary(id = "b")) +
            AnsweredQuestion(vocabulary(id = "c"), correct = false)
        // 2分 + 2分 + 24秒
        assertEquals(4.minutes + 24.seconds, economy.rewardFor(oneWrong))
    }

    @Test
    fun `どんなに短い問題でも報酬は30秒以上`() {
        val stingy = TimeEconomy(EconomyRules(zone = zone, rewardMultiplier = 1))

        assertEquals(30.seconds, stingy.rewardOf(vocabulary()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `1問も答えていなければエラー`() {
        economy.rewardFor(emptyList())
    }

    @Test
    fun `借金がなければ報酬はそのまま残高に入る`() {
        val result = economy.reward(account(balance = 1.minutes), RecoveryTier.SMALL, smallWin, morning)

        assertEquals(4.minutes, result.account.balance)
        val entry = result.entries.single()
        assertEquals(LedgerEntryType.QUIZ_REWARD, entry.type)
        assertEquals(3.minutes, entry.balanceChange)
        assertEquals(Duration.ZERO, entry.debtChange)
        assertEquals("SMALL 1/1", entry.note)
    }

    @Test
    fun `報酬より借金が多ければ全額が返済に回る`() {
        val result = economy.reward(account(debt = 5.minutes), RecoveryTier.SMALL, smallWin, morning)

        assertEquals(Duration.ZERO, result.account.balance)
        assertEquals(2.minutes, result.account.debt)
        assertTrue(result.account.isBlocked)
    }

    @Test
    fun `借金を返し終えた残りは残高に入る`() {
        val result = economy.reward(account(debt = 1.minutes), RecoveryTier.SMALL, smallWin, morning)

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
    fun `監視がオフの間の使用は、残高から引き、足りない分は借金になる`() {
        val result = economy.chargeUntracked(account(balance = 5.minutes), 12.minutes, morning, "com.example.sns")

        assertEquals(Duration.ZERO, result.account.balance)
        assertEquals(7.minutes, result.account.debt)
        val entry = result.entries.single()
        assertEquals(LedgerEntryType.UNTRACKED_USAGE, entry.type)
        assertEquals((-5).minutes, entry.balanceChange)
        assertEquals(7.minutes, entry.debtChange)
        assertEquals("com.example.sns", entry.note)
    }

    @Test
    fun `監視がオフの間の使用が残高で足りれば、借金にはならない`() {
        val result = economy.chargeUntracked(account(balance = 10.minutes), 4.minutes, morning, "com.example.sns")

        assertEquals(6.minutes, result.account.balance)
        assertEquals(Duration.ZERO, result.account.debt)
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

        // 翌日にさっと（1問）：先に利子で 11分になり、そこから 3分返済
        val result = economy.reward(start, RecoveryTier.SMALL, smallWin, jst("2026-12-11T08:00"))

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
            apply(
                economy.reward(current, RecoveryTier.MEDIUM, smallWin + correct(vocabulary()), jst("2026-12-11T08:00")),
            )
            apply(economy.claimDailyGrant(current, jst("2026-12-11T08:01")))
            apply(
                economy.reward(
                    current,
                    RecoveryTier.LARGE,
                    correct(*reading(3, 90).toTypedArray()),
                    jst("2026-12-11T09:00"),
                ),
            )
        }

        assertEquals(current.balance, entries.fold(Duration.ZERO) { sum, e -> sum + e.balanceChange })
        assertEquals(current.debt, entries.fold(Duration.ZERO) { sum, e -> sum + e.debtChange })
        assertEquals(current.balance, entries.last().balanceAfter)
        assertEquals(current.debt, entries.last().debtAfter)
    }
}
