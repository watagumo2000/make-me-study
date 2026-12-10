package com.makemestudy.core.domain.stats

import com.makemestudy.core.domain.economy.EconomyRules
import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.model.AnswerRecord
import com.makemestudy.core.model.LedgerEntry
import com.makemestudy.core.model.LedgerEntryType
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.model.TagStats
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyStatsCalculatorTest {

    private val economy = TimeEconomy(EconomyRules(zone = ZoneId.of("Asia/Tokyo")))
    private val calculator = StudyStatsCalculator(economy)

    /** 日本時間 12/10 12:00 */
    private val now = Instant.parse("2026-12-10T03:00:00Z")
    private val today = LocalDate.of(2026, 12, 10)

    /** 日本時間で [day] の [hour] 時 */
    private fun at(day: LocalDate, hour: Int): Instant = day.atTime(hour, 0).atZone(ZoneId.of("Asia/Tokyo")).toInstant()

    private fun answer(day: LocalDate, correct: Boolean = true, id: String = "q", hour: Int = 12) =
        AnswerRecord(id, at(day, hour), correct, RecoveryTier.SMALL)

    private fun entry(
        day: LocalDate,
        type: LedgerEntryType,
        balance: Duration,
        debt: Duration = Duration.ZERO,
        note: String? = null,
    ) = LedgerEntry(at(day, 12), type, balance, debt, Duration.ZERO, Duration.ZERO, note)

    private fun calculate(
        answers: List<AnswerRecord> = emptyList(),
        tags: Map<String, List<String>> = emptyMap(),
        ledger: List<LedgerEntry> = emptyList(),
    ) = calculator.calculate(answers, tags, ledger, now)

    @Test
    fun `何も解いていなければ、すべて0で正答率はなし`() {
        val stats = calculate()

        assertEquals(0, stats.totalAnswers)
        assertNull(stats.accuracy)
        assertEquals(0, stats.currentStreak)
        assertEquals(0, stats.bestStreak)
        assertEquals(7, stats.recentDays.size)
        assertEquals(today, stats.recentDays.last().day)
    }

    @Test
    fun `正答率を数える`() {
        val stats =
            calculate(answers = listOf(answer(today), answer(today, correct = false), answer(today), answer(today)))

        assertEquals(4, stats.totalAnswers)
        assertEquals(0.75f, stats.accuracy)
    }

    @Test
    fun `今日まで3日続いていれば3日連続`() {
        val stats = calculate(answers = (0L..2L).map { answer(today.minusDays(it)) })

        assertEquals(3, stats.currentStreak)
        assertTrue(stats.studiedToday)
    }

    @Test
    fun `今日まだ解いていなくても、昨日まで続いていれば連続は切れていない`() {
        val stats = calculate(answers = (1L..2L).map { answer(today.minusDays(it)) })

        assertEquals(2, stats.currentStreak)
        assertFalse(stats.studiedToday)
    }

    @Test
    fun `おととい以前で途切れていれば、今の連続は0で、最長は残る`() {
        val stats = calculate(answers = (2L..5L).map { answer(today.minusDays(it)) })

        assertEquals(0, stats.currentStreak)
        assertEquals(4, stats.bestStreak)
    }

    @Test
    fun `午前4時より前は前の日として数える`() {
        // 12/10 の 2:00 は 12/9 扱い、12/9 の 12:00 と合わせて1日だけ
        val stats = calculate(answers = listOf(answer(today, hour = 2), answer(today.minusDays(1))))

        assertEquals(1, stats.bestStreak)
        assertFalse(stats.studiedToday)
        assertEquals(2, stats.recentDays[5].answers)
    }

    @Test
    fun `日ごとに稼いだ時間と使った時間を数える。返済に回った分は稼いだ時間に含め、デバッグの記録は除く`() {
        val ledger = listOf(
            entry(today, LedgerEntryType.QUIZ_REWARD, balance = 2.minutes, debt = (-1).minutes),
            entry(today, LedgerEntryType.USAGE, balance = (-30).seconds),
            entry(today, LedgerEntryType.USAGE, balance = (-10).minutes, note = StudyStatsCalculator.DEBUG_USAGE_NOTE),
            entry(today, LedgerEntryType.DAILY_GRANT, balance = 10.minutes),
            entry(today.minusDays(1), LedgerEntryType.USAGE, balance = (-1).minutes),
        )

        val stats = calculate(ledger = ledger)

        assertEquals(3.minutes, stats.recentDays.last().earned)
        assertEquals(30.seconds, stats.recentDays.last().used)
        assertEquals(3.minutes, stats.recentEarned)
        assertEquals(90.seconds, stats.recentUsed)
    }

    @Test
    fun `大きな分野ごとの正答率と、正答率の低い細かい分野を出す`() {
        val tags = mapOf(
            "prep" to listOf("grammar", "preposition", "business"),
            "tense" to listOf("grammar", "tense"),
            "vocab" to listOf("vocabulary"),
        )
        val answers = List(3) { answer(today, correct = false, id = "prep") } +
            List(3) { i -> answer(today, correct = i == 0, id = "tense") } +
            List(2) { answer(today, correct = false, id = "vocab") }

        val stats = calculate(answers = answers, tags = tags)

        assertEquals(
            listOf(TagStats("vocabulary", 2, 0), TagStats("grammar", 6, 1)),
            stats.categories,
        )
        // 大きな分野と話題のタグ（business）は苦手なところに出さない。正答率の低い順
        assertEquals(listOf("preposition", "tense"), stats.weakTags.map { it.tag })
    }

    @Test
    fun `解いた数が少ない分野や、正答率が8割以上の分野は苦手なところに出さない`() {
        val tags = mapOf("few" to listOf("modal"), "good" to listOf("tense"))
        val answers = List(2) { answer(today, correct = false, id = "few") } +
            List(5) { i -> answer(today, correct = i != 0, id = "good") }

        assertTrue(calculate(answers = answers, tags = tags).weakTags.isEmpty())
    }
}
