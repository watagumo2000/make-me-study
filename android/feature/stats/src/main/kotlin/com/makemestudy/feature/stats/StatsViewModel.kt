package com.makemestudy.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.makemestudy.core.data.repository.StatsRepository
import com.makemestudy.core.model.StudyStats
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

sealed interface StatsUiState {
    data object Loading : StatsUiState

    data class Ready(val stats: StudyStats) : StatsUiState
}

@HiltViewModel
class StatsViewModel @Inject constructor(statsRepository: StatsRepository) : ViewModel() {

    val uiState: StateFlow<StatsUiState> = statsRepository.stats
        .map<StudyStats, StatsUiState> { StatsUiState.Ready(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState.Loading)
}
