package com.makemestudy.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.makemestudy.core.data.database.MakeMeStudyDatabase
import com.makemestudy.core.data.repository.RoomTimeAccountRepository
import com.makemestudy.core.domain.economy.AnsweredQuestion
import com.makemestudy.core.domain.economy.BorrowResult
import com.makemestudy.core.domain.economy.EconomyRules
import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.model.LedgerEntryType
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.testing.MutableClock
import com.makemestudy.core.testing.sampleQuestion
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Robolectric：Android の仕組みを PC 上で再現して、実機なしで Room を動かす */
@RunWith(RobolectricTestRunner::class)
class RoomTimeAccountRepositoryTest {

    private lateinit var database: MakeMeStudyDatabase
    private lateinit var repository: RoomTimeAccountRepository

    // 日本時間 2026-12-10 08:00
    private val clock = MutableClock(Instant.parse("2026-12-09T23:00:00Z"))

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MakeMeStudyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val economy = TimeEconomy(EconomyRules(zone = ZoneId.of("Asia/Tokyo")))
        repository = RoomTimeAccountRepository(database.timeAccountDao(), economy, clock)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `まだ何も保存していなければ、残高0の口座が流れてくる`() = runTest {
        repository.account.test {
            val account = awaitItem()
            assertEquals(Duration.ZERO, account.balance)
            assertEquals(LocalDate.parse("2026-12-10"), account.logicalDay)
            assertTrue(account.isBlocked)
        }
    }

    @Test
    fun `操作の結果が保存され、口座の Flow に新しい値が流れる`() = runTest {
        repository.account.test {
            assertEquals(Duration.ZERO, awaitItem().balance)

            repository.claimDailyGrant()
            assertEquals(10.minutes, awaitItem().balance)

            repository.reward(RecoveryTier.SMALL, listOf(AnsweredQuestion(sampleQuestion("q"), correct = true)))
            assertEquals(13.minutes, awaitItem().balance)
        }
    }

    @Test
    fun `家計簿に新しい順で記録される`() = runTest {
        repository.claimDailyGrant()
        repository.spend(2.minutes, "com.example.sns")
        repository.reward(RecoveryTier.SMALL, listOf(AnsweredQuestion(sampleQuestion("q"), correct = false)))

        repository.recentEntries(limit = 10).test {
            val types = awaitItem().map { it.type }
            assertEquals(
                listOf(LedgerEntryType.QUIZ_REWARD, LedgerEntryType.USAGE, LedgerEntryType.DAILY_GRANT),
                types,
            )
        }
    }

    @Test
    fun `借入して日をまたぐと、保存された借金に利子がつく`() = runTest {
        val result = repository.borrow(10.minutes)
        assertTrue(result is BorrowResult.Success)

        clock.advance(24.hours)
        val account = repository.settle()

        // 13分 × 110% = 14分18秒
        assertEquals(14.minutes + 18.seconds, account.debt)
        // 借入枠も1日ぶん戻っている
        assertEquals(60.minutes, repository.borrowableToday())
    }

    @Test
    fun `同時にたくさん書き込んでも計算が食い違わない`() = runTest {
        repository.claimDailyGrant() // 残高 10分

        // 100回同時に1秒ずつ消費する。Mutex がなければ、同じ残高から引いた結果で上書きし合ってしまう
        (1..100).map { async { repository.spend(1.seconds, "com.example.sns") } }.awaitAll()

        repository.account.test {
            assertEquals(10.minutes - 100.seconds, awaitItem().balance)
        }
        val entries = database.timeAccountDao().getAllEntries()
        assertEquals(101, entries.size)
    }
}
