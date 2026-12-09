package com.makemestudy.feature.home

/**
 * ホーム画面に表示する内容。
 * 画面は「この状態をそのまま描くだけ」にして、ロジックは ViewModel に置く（単方向データフロー）。
 */
data class HomeUiState(val phaseLabel: String, val checklist: List<ChecklistItem>) {
    val completedCount: Int get() = checklist.count { it.done }
}

data class ChecklistItem(val title: String, val done: Boolean)
