package com.makemestudy.feature.settings

/** 設定画面に並べるアプリ1行 */
data class AppRow(
    val packageName: String,
    val label: String,
    /** 除外しているか（使っても時間が減らない） */
    val excluded: Boolean,
    /** 必ず使えるアプリ（電話、設定など）で、変更できない */
    val locked: Boolean,
    /** スイッチを切り替えられるか */
    val toggleEnabled: Boolean,
)

sealed interface ExclusionSettingsUiState {
    data object Loading : ExclusionSettingsUiState

    data class Ready(
        val apps: List<AppRow>,
        val query: String,
        /** 時間切れの最中か（このあいだは除外を増やせない） */
        val blocked: Boolean,
    ) : ExclusionSettingsUiState
}
