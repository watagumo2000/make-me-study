package com.makemestudy.feature.home

import com.makemestudy.core.model.LedgerEntry
import com.makemestudy.core.model.RecoveryTier
import kotlin.time.Duration

/**
 * ホーム画面に表示する内容。
 * 画面は「この状態をそのまま描くだけ」にして、ロジックは ViewModel に置く（単方向データフロー）。
 */
sealed interface HomeUiState {
    data object Loading : HomeUiState

    data class Ready(
        val balance: Duration,
        val debt: Duration,
        val recentEntries: List<LedgerEntry>,
        /** 時間の監視（ユーザー補助サービス）がオンか */
        val guardEnabled: Boolean,
        /** 回復メニューの量ごとの、全問正解でもらえる時間の目安 */
        val rewardEstimates: Map<RecoveryTier, Duration> = emptyMap(),
    ) : HomeUiState {
        val isBlocked: Boolean get() = balance == Duration.ZERO
        val hasDebt: Boolean get() = debt > Duration.ZERO
    }
}
