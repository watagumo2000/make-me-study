package com.makemestudy.feature.quiz

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.makemestudy.core.model.RecoveryTier
import kotlinx.serialization.Serializable

/** 画面遷移の行き先：出題。Web のルーターでいう "/quiz/:tier" に当たる */
@Serializable
data class QuizDestination(val tier: RecoveryTier)

fun NavController.navigateToQuiz(tier: RecoveryTier) {
    navigate(QuizDestination(tier))
}

fun NavGraphBuilder.quizScreen(onExit: () -> Unit) {
    composable<QuizDestination> { backStackEntry ->
        val destination = backStackEntry.toRoute<QuizDestination>()
        QuizRoute(tier = destination.tier, onExit = onExit)
    }
}
