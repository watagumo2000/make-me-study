package com.makemestudy.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.makemestudy.core.data.content.ContentRepository
import com.makemestudy.core.model.ContentStatus
import com.makemestudy.core.model.ContentSyncResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 問題データの画面の状態。
 *
 * @property resultMessage 「今すぐ更新」を押した結果。押していなければ null
 */
sealed interface ContentSettingsUiState {
    data object Loading : ContentSettingsUiState

    data class Ready(val status: ContentStatus, val resultMessage: String?) : ContentSettingsUiState
}

@HiltViewModel
class ContentSettingsViewModel @Inject constructor(private val contentRepository: ContentRepository) : ViewModel() {

    private val resultMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ContentSettingsUiState> =
        combine(contentRepository.status, resultMessage) { status, message ->
            ContentSettingsUiState.Ready(status, message)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ContentSettingsUiState.Loading)

    fun syncNow() {
        viewModelScope.launch {
            resultMessage.value = contentRepository.sync().toMessage()
        }
    }
}

internal fun ContentSyncResult.toMessage(): String = when (this) {
    is ContentSyncResult.Failure -> message
    is ContentSyncResult.Success -> buildList {
        if (!changed) add("新しい問題はありませんでした")
        if (added > 0) add("新しいパックを${added}個入れました")
        if (updated > 0) add("${updated}個のパックを新しい版にしました")
        if (removed > 0) add("配信が終わったパックを${removed}個消しました")
        if (rejected.isNotEmpty()) add("形式がまちがっていて入れなかったパックが${rejected.size}個あります")
    }.joinToString("。")
}
