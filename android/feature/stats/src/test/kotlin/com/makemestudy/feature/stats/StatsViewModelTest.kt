package com.makemestudy.feature.stats

import com.makemestudy.core.model.StudyStats
import com.makemestudy.core.testing.FakeStatsRepository
import com.makemestudy.core.testing.MainDispatcherRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class StatsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeStatsRepository()

    @Test
    fun `統計が届くまでは読み込み中、届いたら表示する`() = runTest {
        val viewModel = StatsViewModel(repository)
        assertEquals(StatsUiState.Loading, viewModel.uiState.value)

        val stats = StudyStats(
            totalAnswers = 3,
            totalCorrect = 2,
            currentStreak = 1,
            bestStreak = 1,
            studiedToday = true,
            recentDays = emptyList(),
            categories = emptyList(),
            weakTags = emptyList(),
        )
        repository.emit(stats)

        assertEquals(StatsUiState.Ready(stats), viewModel.uiState.first { it is StatsUiState.Ready })
    }
}
