package com.makemestudy.core.domain.stats

import com.makemestudy.core.model.LedgerEntry
import com.makemestudy.core.model.LedgerEntryType
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Test

class LedgerHistoryTest {

    private val start = Instant.parse("2026-12-11T01:00:00Z")

    /** [atSeconds] 秒後に保存した、[amount] の使用 */
    private fun usage(
        atSeconds: Long,
        amount: Duration = 30.seconds,
        app: String = "youtube",
        balanceAfter: Duration = 10.minutes,
    ) = LedgerEntry(
        at = start.plusSeconds(atSeconds),
        type = LedgerEntryType.USAGE,
        balanceChange = -amount,
        debtChange = Duration.ZERO,
        balanceAfter = balanceAfter,
        debtAfter = Duration.ZERO,
        note = app,
    )

    private fun reward(atSeconds: Long) = LedgerEntry(
        at = start.plusSeconds(atSeconds),
        type = LedgerEntryType.QUIZ_REWARD,
        balanceChange = 3.minutes,
        debtChange = Duration.ZERO,
        balanceAfter = 13.minutes,
        debtAfter = Duration.ZERO,
    )

    /** 古い順に書いて、新しい順（DB から読むのと同じ）にして渡す */
    private fun group(vararg oldestFirst: LedgerEntry) = LedgerHistory.group(oldestFirst.reversed())

    @Test
    fun `同じアプリを続けて使った分は1行にまとめる`() {
        val items = group(usage(30), usage(60), usage(90, balanceAfter = 8.minutes), usage(100, amount = 10.seconds))

        val item = items.single()
        assertEquals(-(100.seconds), item.entry.balanceChange)
        assertEquals(start, item.startedAt)
        assertEquals(start.plusSeconds(100), item.entry.at)
        assertEquals(10.minutes, item.entry.balanceAfter)
    }

    @Test
    fun `別のアプリや別の種類の行をはさむと分ける`() {
        val items = group(usage(30), usage(60, app = "x"), usage(90), reward(100), usage(130))

        assertEquals(5, items.size)
        // 新しい順
        assertEquals(start.plusSeconds(130), items.first().entry.at)
    }

    @Test
    fun `しばらく使わなかったあとは分ける`() {
        // 1回目は 0〜30秒、2回目は10分後から
        val items = group(usage(30), usage(630))

        assertEquals(2, items.size)
        assertEquals(start.plusSeconds(600), items.first().startedAt)
    }

    @Test
    fun `使用以外の行はそのまま`() {
        val items = group(reward(10), reward(20))

        assertEquals(listOf(null, null), items.map { it.startedAt })
        assertEquals(2, items.size)
    }
}
