package com.makemestudy.feature.settings

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** 画面遷移の行き先：問題データ（ダウンロードしたパックと更新） */
@Serializable
data object ContentSettingsDestination

fun NavController.navigateToContentSettings() {
    navigate(ContentSettingsDestination)
}

fun NavGraphBuilder.contentSettingsScreen(onBack: () -> Unit) {
    composable<ContentSettingsDestination> {
        ContentSettingsRoute(onBack = onBack)
    }
}
