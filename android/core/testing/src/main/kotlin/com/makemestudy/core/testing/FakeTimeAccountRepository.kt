package com.makemestudy.core.testing

import com.makemestudy.core.data.repository.TimeAccountRepository
import com.makemestudy.core.domain.economy.AnsweredQuestion
import com.makemestudy.core.domain.economy.BorrowResult
import com.makemestudy.core.domain.economy.EconomyRules
import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.domain.economy.Transition
import com.makemestudy.core.model.LedgerEntry
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.model.TimeAccount
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * DB の代わりにメモリ上で口座を持つ偽物のリポジトリ。計算は本物の [TimeEconomy] を使う。
 * 時刻は [now] を書き換えて動かす。
 */
class FakeTimeAccountRepository(
    var now: Instant = Instant.parse("2026-12-09T23:00:00Z"),
    private val economy: TimeEconomy = TimeEconomy(EconomyRules(zone = ZoneId.of("Asia/Tokyo"))),
) : TimeAccountRepository {

    private val state = MutableStateFlow(TimeAccount.initial(economy.logicalDayOf(now)))
    private val entries = MutableStateFlow<List<LedgerEntry>>(emptyList())

    override val account: Flow<TimeAccount> = state

    val currentAccount: TimeAccount get() = state.value

    /** テストの準備用：口座を直接書き換える */
    fun setAccount(account: TimeAccount) {
        state.value = account
    }

    override fun recentEntries(limit: Int): Flow<List<LedgerEntry>> = entries.map { it.reversed().take(limit) }

    override suspend fun settle(): TimeAccount = apply(economy.settle(state.value, now)).account

    override suspend fun claimDailyGrant(): Transition = apply(economy.claimDailyGrant(state.value, now))

    override suspend fun reward(tier: RecoveryTier, results: List<AnsweredQuestion>): Transition =
        apply(economy.reward(state.value, tier, results, now))

    override suspend fun spend(amount: Duration, packageName: String): Transition =
        apply(economy.spend(state.value, amount, now, packageName))

    override suspend fun chargeUntracked(amount: Duration, packageName: String): Transition =
        apply(economy.chargeUntracked(state.value, amount, now, packageName))

    override suspend fun borrow(amount: Duration): BorrowResult =
        economy.borrow(state.value, amount, now).also { apply(it.transition) }

    override suspend fun borrowableToday(): Duration = economy.borrowableToday(state.value, now)

    private fun apply(transition: Transition): Transition {
        state.value = transition.account
        entries.value += transition.entries
        return transition
    }
}
