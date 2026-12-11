package com.makemestudy.core.data.repository

import com.makemestudy.core.data.database.TimeAccountDao
import com.makemestudy.core.data.database.toEntity
import com.makemestudy.core.data.database.toModel
import com.makemestudy.core.domain.economy.AnsweredQuestion
import com.makemestudy.core.domain.economy.BorrowResult
import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.domain.economy.Transition
import com.makemestudy.core.model.LedgerEntry
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.model.TimeAccount
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Room に保存する [TimeAccountRepository]。
 *
 * 書き込みは「読む → [TimeEconomy] で計算 → 保存」の順で行う。
 * 時間の監視サービスと画面から同時に呼ばれても計算が食い違わないよう、[Mutex] で1つずつ処理する。
 * （アプリ内で1つだけ作られる [Singleton] なので、この Mutex がアプリ全体の鍵になる）
 */
@Singleton
internal class RoomTimeAccountRepository @Inject constructor(
    private val dao: TimeAccountDao,
    private val economy: TimeEconomy,
    private val clock: Clock,
) : TimeAccountRepository {

    private val writeLock = Mutex()

    override val account: Flow<TimeAccount> = dao.observeAccount().map { entity ->
        entity?.toModel() ?: initialAccount(clock.instant())
    }

    override fun recentEntries(limit: Int): Flow<List<LedgerEntry>> =
        dao.observeRecentEntries(limit).map { rows -> rows.map { it.toModel() } }

    override suspend fun settle(): TimeAccount = update { account, now -> economy.settle(account, now) }.account

    override suspend fun claimDailyGrant(): Transition = update { account, now ->
        economy.claimDailyGrant(account, now)
    }

    override suspend fun reward(tier: RecoveryTier, results: List<AnsweredQuestion>): Transition =
        update { account, now -> economy.reward(account, tier, results, now) }

    override suspend fun spend(amount: Duration, packageName: String): Transition =
        update { account, now -> economy.spend(account, amount, now, packageName) }

    override suspend fun chargeUntracked(amount: Duration, packageName: String): Transition =
        update { account, now -> economy.chargeUntracked(account, amount, now, packageName) }

    override suspend fun borrow(amount: Duration): BorrowResult {
        var result: BorrowResult? = null
        update { account, now ->
            economy.borrow(account, amount, now).also { result = it }.transition
        }
        return checkNotNull(result)
    }

    override suspend fun borrowableToday(): Duration =
        economy.borrowableToday(currentAccount(clock.instant()), clock.instant())

    private suspend fun update(operation: (TimeAccount, Instant) -> Transition): Transition = writeLock.withLock {
        val now = clock.instant()
        val transition = operation(currentAccount(now), now)
        dao.save(transition.account.toEntity(), transition.entries.map { it.toEntity() })
        transition
    }

    private suspend fun currentAccount(now: Instant): TimeAccount = dao.getAccount()?.toModel() ?: initialAccount(now)

    private fun initialAccount(now: Instant) = TimeAccount.initial(economy.logicalDayOf(now))
}
