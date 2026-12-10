package com.makemestudy

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.makemestudy.feature.home.HomeDestination
import com.makemestudy.feature.home.homeScreen
import com.makemestudy.feature.quiz.navigateToQuiz
import com.makemestudy.feature.quiz.quizScreen
import com.makemestudy.feature.settings.contentSettingsScreen
import com.makemestudy.feature.settings.exclusionSettingsScreen
import com.makemestudy.feature.settings.navigateToContentSettings
import com.makemestudy.feature.settings.navigateToExclusionSettings
import com.makemestudy.feature.stats.navigateToStats
import com.makemestudy.feature.stats.statsScreen

/**
 * アプリ全体の画面遷移。Web でいう「ルーティングの定義」。
 * 各機能モジュールは自分の画面の登録方法（homeScreen など）だけを公開し、
 * どの画面からどこへ行くかはここで決める（機能モジュールどうしは互いを知らない）。
 */
@Composable
fun MakeMeStudyNavHost(modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = HomeDestination,
        modifier = modifier,
    ) {
        homeScreen(
            onStartQuiz = navController::navigateToQuiz,
            onOpenExclusionSettings = navController::navigateToExclusionSettings,
            onOpenStats = navController::navigateToStats,
            onOpenContentSettings = navController::navigateToContentSettings,
        )
        quizScreen(onExit = navController::popBackStack)
        exclusionSettingsScreen(onBack = navController::popBackStack)
        statsScreen(onBack = navController::popBackStack)
        contentSettingsScreen(onBack = navController::popBackStack)
    }
}
