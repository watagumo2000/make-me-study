package com.makemestudy.feature.stats

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** 画面遷移の行き先：学習の記録（統計） */
@Serializable
data object StatsDestination

fun NavController.navigateToStats() {
    navigate(StatsDestination)
}

fun NavGraphBuilder.statsScreen(onBack: () -> Unit) {
    composable<StatsDestination> {
        StatsRoute(onBack = onBack)
    }
}
