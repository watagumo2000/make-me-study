package com.makemestudy.feature.home

import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeViewModelTest {

    @Test
    fun `初期状態でフェーズ0の進み具合が表示される`() = runTest {
        val viewModel = HomeViewModel()

        viewModel.uiState.test {
            val state = awaitItem()
            assertTrue(state.phaseLabel.startsWith("フェーズ0"))
            assertEquals(2, state.completedCount)
            assertEquals(4, state.checklist.size)
        }
    }
}
