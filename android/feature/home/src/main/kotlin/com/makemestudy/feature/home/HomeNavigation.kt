package com.makemestudy.feature.home

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.makemestudy.core.model.RecoveryTier
import kotlinx.serialization.Serializable

/** 画面遷移の行き先：ホーム。Web のルーターでいう "/" に当たる */
@Serializable
data object HomeDestination

fun NavGraphBuilder.homeScreen(
    onStartQuiz: (RecoveryTier) -> Unit,
    onOpenExclusionSettings: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenContentSettings: () -> Unit,
) {
    composable<HomeDestination> {
        HomeRoute(
            onStartQuiz = onStartQuiz,
            onOpenExclusionSettings = onOpenExclusionSettings,
            onOpenStats = onOpenStats,
            onOpenContentSettings = onOpenContentSettings,
        )
    }
}
