package com.makemestudy.guard.overlay

import com.makemestudy.core.domain.economy.EconomyRules
import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.testing.FakeQuestionRepository
import com.makemestudy.core.testing.FakeTimeAccountRepository
import com.makemestudy.core.testing.MainDispatcherRule
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BlockViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val economy = TimeEconomy(EconomyRules(zone = ZoneId.of("Asia/Tokyo")))
    private val repository = FakeTimeAccountRepository(economy = economy)

    // MainDispatcherRule が Main を差し替えた後に作るよう、最初に使うときに作る
    private val viewModel by lazy { BlockViewModel(repository, economy, FakeQuestionRepository()) }

    private val state get() = checkNotNull(viewModel.uiState.value)

    @Test
    fun `借入の選択肢と、増える借金を表示する`() {
        assertEquals(60.minutes, state.borrowableToday)
        assertEquals(listOf(5.minutes, 10.minutes, 15.minutes), state.borrowOptions.map { it.amount })
        assertEquals(
            listOf(6.minutes + 30.seconds, 13.minutes, 19.minutes + 30.seconds),
            state.borrowOptions.map { it.debtAdded },
        )
        assertTrue(state.borrowOptions.all { it.available })
    }

    @Test
    fun `選んだだけでは借りず、確認してから借りる`() = runTest {
        val tenMinutes = state.borrowOptions[1]

        viewModel.requestBorrow(tenMinutes)
        assertEquals(tenMinutes, state.confirming)
        assertEquals(Duration.ZERO, repository.currentAccount.balance)

        viewModel.confirmBorrow()

        assertNull(state.confirming)
        assertEquals(10.minutes, repository.currentAccount.balance)
        assertEquals(13.minutes, repository.currentAccount.debt)
        assertEquals(50.minutes, state.borrowableToday)
    }

    @Test
    fun `やめると借りない`() {
        viewModel.requestBorrow(state.borrowOptions[0])

        viewModel.cancelBorrow()

        assertNull(state.confirming)
        assertEquals(Duration.ZERO, repository.currentAccount.balance)
    }

    @Test
    fun `上限の残りより多い選択肢は選べない`() {
        repository.setAccount(repository.currentAccount.copy(borrowedToday = 50.minutes))

        assertEquals(10.minutes, state.borrowableToday)
        assertEquals(listOf(true, true, false), state.borrowOptions.map { it.available })

        viewModel.requestBorrow(state.borrowOptions[2])
        assertNull(state.confirming)
        assertFalse(state.borrowOptions[2].available)
    }
}
