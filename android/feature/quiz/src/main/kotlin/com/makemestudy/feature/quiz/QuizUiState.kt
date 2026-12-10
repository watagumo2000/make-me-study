package com.makemestudy.feature.quiz

import com.makemestudy.core.domain.quiz.PresentedQuestion
import com.makemestudy.core.model.RecoveryTier
import kotlin.time.Duration

sealed interface QuizUiState {
    /** 問題の読み込み中、または報酬の保存中 */
    data object Loading : QuizUiState

    /** 出せる問題がない */
    data object NoQuestions : QuizUiState

    /**
     * 問題に答えているところ。
     *
     * @property questionNumber 何問目か（1から数える）
     * @property selectedIndex 選んだ選択肢。null ならまだ選んでいない
     * @property correctCount ここまでの正解数（この問題を含む）
     */
    data class Answering(
        val tier: RecoveryTier,
        val questionNumber: Int,
        val questionCount: Int,
        val question: PresentedQuestion,
        val selectedIndex: Int?,
        val correctCount: Int,
    ) : QuizUiState {
        val isAnswered: Boolean get() = selectedIndex != null
        val isCorrect: Boolean get() = selectedIndex == question.correctIndex
        val isLastQuestion: Boolean get() = questionNumber == questionCount
    }

    /**
     * 全問答え終わった。
     *
     * @property earned 回復した時間（返済に回った分も含む）
     * @property repaid そのうち借金の返済に回った時間
     */
    data class Finished(
        val tier: RecoveryTier,
        val correctCount: Int,
        val questionCount: Int,
        val earned: Duration,
        val repaid: Duration,
        val balanceAfter: Duration,
    ) : QuizUiState
}
