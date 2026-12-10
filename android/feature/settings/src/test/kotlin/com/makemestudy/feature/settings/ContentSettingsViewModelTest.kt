package com.makemestudy.feature.settings

import app.cash.turbine.test
import com.makemestudy.core.model.ContentSyncResult
import com.makemestudy.core.testing.FakeContentRepository
import com.makemestudy.core.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ContentSettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeContentRepository()
    private val viewModel by lazy { ContentSettingsViewModel(repository) }

    @Test
    fun `今すぐ更新を押すと更新し、結果を表示する`() = runTest {
        repository.nextResult = ContentSyncResult.Success(added = 1, updated = 2, removed = 0, rejected = emptyList())

        viewModel.uiState.test {
            assertEquals(null, (awaitItem() as ContentSettingsUiState.Ready).resultMessage)

            viewModel.syncNow()

            val ready = awaitItem() as ContentSettingsUiState.Ready
            assertEquals(1, repository.syncCount)
            assertEquals("新しいパックを1個入れました。2個のパックを新しい版にしました", ready.resultMessage)
        }
    }

    @Test
    fun `結果の文`() {
        assertEquals(
            "新しい問題はありませんでした",
            ContentSyncResult.Success(added = 0, updated = 0, removed = 0, rejected = emptyList()).toMessage(),
        )
        assertEquals(
            "新しい問題はありませんでした。形式がまちがっていて入れなかったパックが1個あります",
            ContentSyncResult.Success(added = 0, updated = 0, removed = 0, rejected = listOf("x: 壊れている")).toMessage(),
        )
        assertEquals("ネットにつながりませんでした", ContentSyncResult.Failure("ネットにつながりませんでした").toMessage())
    }
}
