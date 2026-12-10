package com.makemestudy.feature.settings

import com.makemestudy.core.testing.FakeExclusionSettingsRepository
import com.makemestudy.core.testing.FakeInstalledAppsSource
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

class ExclusionSettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val apps = FakeInstalledAppsSource()
    private val exclusions = FakeExclusionSettingsRepository(initial = setOf("com.example.maps"))
    private val account = FakeTimeAccountRepository()

    private val viewModel by lazy {
        ExclusionSettingsViewModel(apps, exclusions, account, mainDispatcherRule.testDispatcher)
    }

    private suspend fun ready() = viewModel.uiState.filterIsInstance<ExclusionSettingsUiState.Ready>().first()

    private suspend fun row(packageName: String) = ready().apps.single { it.packageName == packageName }

    @Test
    fun `必ず使えるアプリ、除外しているアプリ、その他の順に並ぶ`() = runTest {
        account.setAccount(account.currentAccount.copy(balance = 10.minutes))

        assertEquals(
            listOf("設定", "地図", "カメラ", "SNS", "動画"),
            ready().apps.map { it.label },
        )
    }

    @Test
    fun `必ず使えるアプリは除外扱いで、切り替えられない`() = runTest {
        val settings = row("com.example.settings")

        assertTrue(settings.excluded)
        assertTrue(settings.locked)
        assertFalse(settings.toggleEnabled)
    }

    @Test
    fun `残高があれば除外を追加できる`() = runTest {
        account.setAccount(account.currentAccount.copy(balance = 10.minutes))

        viewModel.setExcluded(row("com.example.sns"), excluded = true)

        assertTrue("com.example.sns" in exclusions.excludedPackages.value)
    }

    @Test
    fun `時間切れの間は除外を増やせないが、外すことはできる`() = runTest {
        // 残高 0（初期状態）
        val state = ready()
        assertTrue(state.blocked)
        assertFalse(row("com.example.sns").toggleEnabled)
        assertTrue(row("com.example.maps").toggleEnabled)

        viewModel.setExcluded(row("com.example.sns"), excluded = true)
        viewModel.setExcluded(row("com.example.maps"), excluded = false)

        assertEquals(emptySet<String>(), exclusions.excludedPackages.value)
    }

    @Test
    fun `名前で絞り込める`() = runTest {
        viewModel.setQuery("動")

        assertEquals(listOf("動画"), ready().apps.map { it.label })
    }
}
