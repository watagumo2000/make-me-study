package com.makemestudy.feature.settings

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** 画面遷移の行き先：除外アプリの設定 */
@Serializable
data object ExclusionSettingsDestination

fun NavController.navigateToExclusionSettings() {
    navigate(ExclusionSettingsDestination)
}

fun NavGraphBuilder.exclusionSettingsScreen(onBack: () -> Unit) {
    composable<ExclusionSettingsDestination> {
        ExclusionSettingsRoute(onBack = onBack)
    }
}
