package com.makemestudy.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.makemestudy.core.data.repository.GuardStatusRepository
import com.makemestudy.core.data.repository.TimeAccountRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ホーム画面の状態を持つ ViewModel。
 * Web でいうと「コンポーネントの外にある状態ストア」。画面が回転しても状態が消えない。
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val timeAccountRepository: TimeAccountRepository,
    guardStatusRepository: GuardStatusRepository,
) : ViewModel() {

    /**
     * 口座・家計簿・監視の状態の3つの Flow を合わせて、画面の状態を作る。
     * WhileSubscribed(5秒)：画面が見えなくなって5秒たったら監視を止める（画面回転では止めない）。
     */
    val uiState: StateFlow<HomeUiState> = combine(
        timeAccountRepository.account,
        timeAccountRepository.recentEntries(limit = RECENT_ENTRY_COUNT),
        guardStatusRepository.isGuardEnabled,
    ) { account, entries, guardEnabled ->
        HomeUiState.Ready(
            balance = account.balance,
            debt = account.debt,
            recentEntries = entries,
            guardEnabled = guardEnabled,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState.Loading,
    )

    init {
        // 毎朝の無料時間を受け取る（同じ日なら何も起きない）。
        // 通常はロック解除のときに時間の監視サービスが受け取るが、監視がオフでも受け取れるよう、ここでも受け取る
        viewModelScope.launch { timeAccountRepository.claimDailyGrant() }
    }

    /** デバッグ版の動作確認用：残高を使い切ってブロック画面を出す */
    fun drainBalanceForDebug() {
        viewModelScope.launch {
            val balance = timeAccountRepository.account.first().balance
            timeAccountRepository.spend(balance, packageName = "debug")
        }
    }

    private companion object {
        const val RECENT_ENTRY_COUNT = 20
    }
}
