package com.makemestudy.feature.home

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * ホーム画面の状態を持つ ViewModel。
 * Web でいうと「コンポーネントの外にある状態ストア」。画面が回転しても状態が消えない。
 *
 * フェーズ0では固定の内容を返すだけ。フェーズ1で残高（時間）を扱う Repository を注入する。
 */
@HiltViewModel
class HomeViewModel @Inject constructor() : ViewModel() {

    private val _uiState = MutableStateFlow(
        HomeUiState(
            phaseLabel = "フェーズ0：環境構築",
            checklist = listOf(
                ChecklistItem("プロジェクトの骨組み", done = true),
                ChecklistItem("実機で起動", done = true),
                ChecklistItem("時間の計測（フェーズ1）", done = false),
                ChecklistItem("問題の出題（フェーズ1）", done = false),
            ),
        ),
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()
}
