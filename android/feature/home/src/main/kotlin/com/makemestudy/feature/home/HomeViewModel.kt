package com.makemestudy.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.makemestudy.core.data.repository.TimeAccountRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ホーム画面の状態を持つ ViewModel。
 * Web でいうと「コンポーネントの外にある状態ストア」。画面が回転しても状態が消えない。
 */
@HiltViewModel
class HomeViewModel @Inject constructor(private val timeAccountRepository: TimeAccountRepository) : ViewModel() {

    /**
     * 口座と家計簿の2つの Flow を合わせて、画面の状態を作る。
     * WhileSubscribed(5秒)：画面が見えなくなって5秒たったら監視を止める（画面回転では止めない）。
     */
    val uiState: StateFlow<HomeUiState> = combine(
        timeAccountRepository.account,
        timeAccountRepository.recentEntries(limit = RECENT_ENTRY_COUNT),
    ) { account, entries ->
        HomeUiState.Ready(
            balance = account.balance,
            debt = account.debt,
            recentEntries = entries,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState.Loading,
    )

    init {
        // 毎朝の無料時間を受け取る（同じ日なら何も起きない）。
        // 本来は「ロック解除のとき」に受け取るが、時間の監視サービスができるまではアプリを開いたときに受け取る
        viewModelScope.launch { timeAccountRepository.claimDailyGrant() }
    }

    private companion object {
        const val RECENT_ENTRY_COUNT = 20
    }
}
