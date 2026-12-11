package com.makemestudy.feature.home

import com.makemestudy.core.data.usage.UnsavedUsage
import com.makemestudy.core.model.InstalledApp
import com.makemestudy.core.model.LedgerEntryType
import com.makemestudy.core.testing.FakeGuardStatusRepository
import com.makemestudy.core.testing.FakeInstalledAppsSource
import com.makemestudy.core.testing.FakeQuestionRepository
import com.makemestudy.core.testing.FakeTimeAccountRepository
import com.makemestudy.core.testing.MainDispatcherRule
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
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
    private val unsavedUsage = UnsavedUsage()
    private val questions = FakeQuestionRepository()
    private val apps = FakeInstalledAppsSource(
        apps = listOf(InstalledApp("com.google.android.youtube", "YouTube")),
    )

    private fun viewModel() =
        HomeViewModel(repository, guardStatus, unsavedUsage, questions, apps, mainDispatcherRule.testDispatcher)

    @Test
    fun `画面を開くと毎朝の無料時間を受け取り、残高に反映される`() = runTest {
        val viewModel = viewModel()

        val state = viewModel.uiState.filterIsInstance<HomeUiState.Ready>().first()

        assertEquals(10.minutes, state.balance)
        assertEquals(LedgerEntryType.DAILY_GRANT, state.recentEntries.single().entry.type)
    }

    @Test
    fun `借金があると状態に反映される`() = runTest {
        repository.borrow(10.minutes)
        val viewModel = viewModel()

        val state = viewModel.uiState.filterIsInstance<HomeUiState.Ready>().first()

        assertTrue(state.hasDebt)
        // 借金 13分 のうち 10分 を無料時間で返済
        assertEquals(3.minutes, state.debt)
        assertEquals(10.minutes, state.balance)
    }

    @Test
    fun `時間の監視のオンとオフが状態に反映される`() = runTest {
        val viewModel = viewModel()
        assertFalse(viewModel.uiState.filterIsInstance<HomeUiState.Ready>().first().guardEnabled)

        guardStatus.isGuardEnabled.value = true

        assertTrue(viewModel.uiState.filterIsInstance<HomeUiState.Ready>().first { it.guardEnabled }.guardEnabled)
    }

    @Test
    fun `まだ保存していない使用時間も残高から引いて表示する`() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.filterIsInstance<HomeUiState.Ready>().first { it.balance == 10.minutes }

        unsavedUsage.update(1.minutes)
        assertEquals(
            9.minutes,
            viewModel.uiState.filterIsInstance<HomeUiState.Ready>().first {
                it.balance < 10.minutes
            }.balance,
        )

        // 残高より多くても、0 より下には表示しない
        unsavedUsage.update(20.minutes)
        assertEquals(
            Duration.ZERO,
            viewModel.uiState.filterIsInstance<HomeUiState.Ready>().first {
                it.balance <
                    9.minutes
            }.balance,
        )
    }

    @Test
    fun `回復メニューの目安を表示する`() = runTest {
        val viewModel = viewModel()

        val state = viewModel.uiState.filterIsInstance<HomeUiState.Ready>().first { it.rewardEstimates.isNotEmpty() }

        assertEquals(questions.estimates, state.rewardEstimates)
    }

    @Test
    fun `続けて使った分は履歴で1行にまとめ、アプリ名を出す`() = runTest {
        repository.claimDailyGrant()
        repeat(4) { repository.spend(30.seconds, packageName = "com.google.android.youtube") }
        val viewModel = viewModel()

        val state = viewModel.uiState.filterIsInstance<HomeUiState.Ready>().first { it.appLabels.isNotEmpty() }

        val usage = state.recentEntries.filter { it.entry.type == LedgerEntryType.USAGE }
        assertEquals(-(2.minutes), usage.single().entry.balanceChange)
        assertEquals("YouTube", state.appLabels["com.google.android.youtube"])
    }
}
