package com.makemestudy.core.testing

import com.makemestudy.core.data.repository.StatsRepository
import com.makemestudy.core.model.StudyStats
import kotlinx.coroutines.flow.MutableSharedFlow

/** [emit] した統計をそのまま流す偽物のリポジトリ */
class FakeStatsRepository : StatsRepository {
    private val flow = MutableSharedFlow<StudyStats>(replay = 1)

    override val stats = flow

    fun emit(stats: StudyStats) {
        flow.tryEmit(stats)
    }
}
