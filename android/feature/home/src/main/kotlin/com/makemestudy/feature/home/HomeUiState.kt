package com.makemestudy.feature.home

import com.makemestudy.core.domain.stats.LedgerHistoryItem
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
        /** 最近の履歴（使用時間は続けて使った分をまとめてある） */
        val recentEntries: List<LedgerHistoryItem>,
        /** パッケージ名 → アプリの表示名（使用の行に出す） */
        val appLabels: Map<String, String> = emptyMap(),
        /** 時間の監視（ユーザー補助サービス）がオンか */
        val guardEnabled: Boolean,
        /** 「使用状況へのアクセス」が許可されているか（ズル対策に使う） */
        val usageAccessGranted: Boolean = true,
        /** 回復メニューの量ごとの、全問正解でもらえる時間の目安 */
        val rewardEstimates: Map<RecoveryTier, Duration> = emptyMap(),
    ) : HomeUiState {
        val isBlocked: Boolean get() = balance == Duration.ZERO
        val hasDebt: Boolean get() = debt > Duration.ZERO
    }
}
