package com.makemestudy.feature.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.makemestudy.core.data.repository.QuestionRepository
import com.makemestudy.core.data.repository.TimeAccountRepository
import com.makemestudy.core.domain.quiz.present
import com.makemestudy.core.model.LedgerEntryType
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.RecoveryTier
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 出題画面の ViewModel。
 *
 * [tier]（回復の種類）は画面を開く側が決めるので、Hilt の assisted injection で受け取る。
 * （リポジトリは Hilt が用意し、tier だけを呼び出し側が渡す）
 */
@HiltViewModel(assistedFactory = QuizViewModel.Factory::class)
class QuizViewModel @AssistedInject constructor(
    @Assisted private val tier: RecoveryTier,
    private val questionRepository: QuestionRepository,
    private val timeAccountRepository: TimeAccountRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(tier: RecoveryTier): QuizViewModel
    }

    private val _uiState = MutableStateFlow<QuizUiState>(QuizUiState.Loading)
    val uiState: StateFlow<QuizUiState> = _uiState.asStateFlow()

    private var questions: List<Question> = emptyList()

    init {
        start()
    }

    /** 新しい問題セットを読み込んで始める（「もう一度」でも使う） */
    fun start() {
        _uiState.value = QuizUiState.Loading
        viewModelScope.launch {
            questions = questionRepository.pickQuestions(questionCountFor(tier))
            _uiState.value = if (questions.isEmpty()) {
                QuizUiState.NoQuestions
            } else {
                answering(index = 0, correctCount = 0)
            }
        }
    }

    /** 選択肢を選ぶ。1問につき最初の1回だけ有効 */
    fun selectChoice(index: Int) {
        val state = _uiState.value as? QuizUiState.Answering ?: return
        if (state.isAnswered) return

        val correct = state.question.isCorrect(index)
        _uiState.value = state.copy(
            selectedIndex = index,
            correctCount = state.correctCount + if (correct) 1 else 0,
        )
        viewModelScope.launch {
            questionRepository.recordAnswer(state.question.question.id, correct, tier)
        }
    }

    /** 次の問題へ。最後の問題なら報酬を受け取って結果を出す */
    fun next() {
        val state = _uiState.value as? QuizUiState.Answering ?: return
        if (!state.isAnswered) return

        if (!state.isLastQuestion) {
            _uiState.value = answering(index = state.questionNumber, correctCount = state.correctCount)
            return
        }

        // 保存中に「次へ」を連打されても、報酬を2回受け取らないよう先に状態を変える
        _uiState.value = QuizUiState.Loading
        viewModelScope.launch {
            val transition = timeAccountRepository.reward(tier, state.correctCount, state.questionCount)
            val entry = transition.entries.last { it.type == LedgerEntryType.QUIZ_REWARD }
            val repaid = -entry.debtChange
            _uiState.value = QuizUiState.Finished(
                tier = tier,
                correctCount = state.correctCount,
                questionCount = state.questionCount,
                earned = entry.balanceChange + repaid,
                repaid = repaid,
                balanceAfter = transition.account.balance,
            )
        }
    }

    private fun answering(index: Int, correctCount: Int) = QuizUiState.Answering(
        tier = tier,
        questionNumber = index + 1,
        questionCount = questions.size,
        question = questions[index].present(),
        selectedIndex = null,
        correctCount = correctCount,
    )

    internal companion object {
        fun questionCountFor(tier: RecoveryTier): Int = when (tier) {
            RecoveryTier.SMALL -> 1
            RecoveryTier.MEDIUM -> 5
            RecoveryTier.LARGE -> 5
        }
    }
}
