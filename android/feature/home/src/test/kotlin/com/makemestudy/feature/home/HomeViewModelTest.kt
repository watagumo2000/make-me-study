package com.makemestudy.feature.home

import com.makemestudy.core.model.LedgerEntryType
import com.makemestudy.core.testing.FakeGuardStatusRepository
import com.makemestudy.core.testing.FakeTimeAccountRepository
import com.makemestudy.core.testing.MainDispatcherRule
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeTimeAccountRepository()
    private val guardStatus = FakeGuardStatusRepository(enabled = false)

    @Test
    fun `画面を開くと毎朝の無料時間を受け取り、残高に反映される`() = runTest {
        val viewModel = HomeViewModel(repository, guardStatus)

        val state = viewModel.uiState.filterIsInstance<HomeUiState.Ready>().first()

        assertEquals(10.minutes, state.balance)
        assertEquals(LedgerEntryType.DAILY_GRANT, state.recentEntries.single().type)
    }

    @Test
    fun `借金があると状態に反映される`() = runTest {
        repository.borrow(10.minutes)
        val viewModel = HomeViewModel(repository, guardStatus)

        val state = viewModel.uiState.filterIsInstance<HomeUiState.Ready>().first()

        assertTrue(state.hasDebt)
        // 借金 13分 のうち 10分 を無料時間で返済
        assertEquals(3.minutes, state.debt)
        assertEquals(10.minutes, state.balance)
    }

    @Test
    fun `時間の監視のオンとオフが状態に反映される`() = runTest {
        val viewModel = HomeViewModel(repository, guardStatus)
        assertFalse(viewModel.uiState.filterIsInstance<HomeUiState.Ready>().first().guardEnabled)

        guardStatus.isGuardEnabled.value = true

        assertTrue(viewModel.uiState.filterIsInstance<HomeUiState.Ready>().first { it.guardEnabled }.guardEnabled)
    }
}
