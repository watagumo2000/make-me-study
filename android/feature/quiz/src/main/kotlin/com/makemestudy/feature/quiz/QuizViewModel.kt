package com.makemestudy.feature.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.makemestudy.core.data.repository.QuestionRepository
import com.makemestudy.core.data.repository.TimeAccountRepository
import com.makemestudy.core.domain.economy.AnsweredQuestion
import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.domain.quiz.present
import com.makemestudy.core.model.LedgerEntryType
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.RecoveryTier
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlin.time.toKotlinDuration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 出題画面の ViewModel。
 *
 * [tier]（回復メニューで選んだ量）は画面を開く側が決めるので、Hilt の assisted injection で受け取る。
 * （リポジトリは Hilt が用意し、tier だけを呼び出し側が渡す）
 */
@HiltViewModel(assistedFactory = QuizViewModel.Factory::class)
class QuizViewModel @AssistedInject constructor(
    @Assisted private val tier: RecoveryTier,
    private val questionRepository: QuestionRepository,
    private val timeAccountRepository: TimeAccountRepository,
    private val economy: TimeEconomy,
    private val clock: Clock,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(tier: RecoveryTier): QuizViewModel
    }

    private val _uiState = MutableStateFlow<QuizUiState>(QuizUiState.Loading)
    val uiState: StateFlow<QuizUiState> = _uiState.asStateFlow()

    private var questions: List<Question> = emptyList()

    /** 答えた問題と結果。最後にまとめて報酬を計算する */
    private val results = mutableListOf<AnsweredQuestion>()

    /** 今の問題を出した時刻。答えるまでの時間を測る（単語の覚え具合に使う） */
    private var shownAt: Instant = clock.instant()

    init {
        start()
    }

    /** 新しい問題セットを読み込んで始める（「もう一度」でも使う） */
    fun start() {
        _uiState.value = QuizUiState.Loading
        results.clear()
        viewModelScope.launch {
            questions = questionRepository.pickQuestions(tier, exclude = emptySet())
            _uiState.value = if (questions.isEmpty()) {
                QuizUiState.NoQuestions
            } else {
                answering(index = 0, correctCount = 0)
            }
        }
    }

    /** 4択の選択肢を選ぶ。1問につき最初の1回だけ有効 */
    fun selectChoice(index: Int) {
        val state = _uiState.value as? QuizUiState.Answering ?: return
        if (state.isAnswered || state.question.isWordOrder || state.isTranslation) return
        complete(state.copy(selectedIndex = index), correct = state.question.isCorrect(index))
    }

    /**
     * 単語・英訳・和訳の「わからない」。当てずっぽうで正解して「覚えた」と記録されないよう、不正解として答えを見せる。
     * 英訳・和訳では、訳を書かずに模範訳を見ることになるので、報酬も不正解と同じ
     */
    fun giveUp() {
        val state = _uiState.value as? QuizUiState.Answering ?: return
        if (state.isAnswered || !state.canGiveUp) return
        complete(state.copy(gaveUp = true), correct = false)
    }

    /** 英訳・和訳：書いている訳を変える */
    fun updateTranslation(text: String) {
        val state = _uiState.value as? QuizUiState.Answering ?: return
        if (!state.isTranslation || state.revealed || state.isAnswered) return
        _uiState.value = state.copy(written = text)
    }

    /** 英訳・和訳：書いた訳の答え合わせ（模範訳を見せる）。このあと自分で採点する（[selfGrade]） */
    fun checkTranslation() {
        val state = _uiState.value as? QuizUiState.Answering ?: return
        if (!state.canCheckTranslation) return
        _uiState.value = state.copy(revealed = true)
    }

    /**
     * 英訳・和訳：模範訳と見比べて、自分で採点する。[correct] は復習の予定（まちがえた文は早めにまた出る）に使う。
     * 訳を書いて答え合わせしたので、時間は採点に関係なく満額もらえる（TranslationAttempt）
     */
    fun selfGrade(correct: Boolean) {
        val state = _uiState.value as? QuizUiState.Answering ?: return
        if (!state.canSelfGrade) return
        complete(state, correct, fullReward = true)
    }

    /** 並べ替え：語句（[QuizUiState.Answering.question] の choices の位置）を、文の最後に置く */
    fun placeToken(tokenIndex: Int) {
        val state = _uiState.value as? QuizUiState.Answering ?: return
        if (state.isAnswered || tokenIndex !in state.remainingTokens) return
        _uiState.value = state.copy(arrangement = state.arrangement + tokenIndex)
    }

    /** 並べ替え：置いた語句を外して、選べる語句に戻す（[position] は文の中の位置） */
    fun removeToken(position: Int) {
        val state = _uiState.value as? QuizUiState.Answering ?: return
        if (state.isAnswered || position !in state.arrangement.indices) return
        _uiState.value = state.copy(arrangement = state.arrangement.filterIndexed { i, _ -> i != position })
    }

    /** 並べ替え：すべての語句を置いたら答え合わせする */
    fun submitOrder() {
        val state = _uiState.value as? QuizUiState.Answering ?: return
        if (!state.canSubmitOrder) return
        complete(state, correct = state.question.isCorrectOrder(state.arrangement))
    }

    /** 答えを確定する。[fullReward] なら満額、そうでなければ不正解の分の時間をもらう */
    private fun complete(state: QuizUiState.Answering, correct: Boolean, fullReward: Boolean = correct) {
        _uiState.value = state.copy(
            result = correct,
            correctCount = state.correctCount + if (correct) 1 else 0,
        )
        results += AnsweredQuestion(state.question.question, correct = fullReward)
        val responseTime = Duration.between(shownAt, clock.instant()).toKotlinDuration()
        viewModelScope.launch {
            questionRepository.recordAnswer(state.question.question.id, correct, tier, responseTime)
        }
    }

    /**
     * 次の問題へ。最後の問題なら報酬を受け取って結果を出す。
     * 「好きなだけ」なら、用意した問題を出し切ったら続きを選ぶ（出す問題がなくなったら終わる）
     */
    fun next() {
        val state = _uiState.value as? QuizUiState.Answering ?: return
        if (!state.isAnswered) return

        if (state.questionNumber < questions.size) {
            _uiState.value = answering(index = state.questionNumber, correctCount = state.correctCount)
            return
        }
        if (!tier.endless) {
            finish(state.correctCount)
            return
        }

        _uiState.value = QuizUiState.Loading
        viewModelScope.launch {
            val more = questionRepository.pickQuestions(tier, exclude = questions.map { it.id }.toSet())
            if (more.isEmpty()) {
                finish(state.correctCount)
            } else {
                questions = questions + more
                _uiState.value = answering(index = state.questionNumber, correctCount = state.correctCount)
            }
        }
    }

    /** 「好きなだけ」をここで終わり、答えた分の時間を受け取る。答えていない今の問題は数えない */
    fun stop() {
        val state = _uiState.value as? QuizUiState.Answering ?: return
        if (!state.canStop) return
        finish(state.correctCount)
    }

    private fun finish(correctCount: Int) {
        // 保存中に「次へ」を連打されても、報酬を2回受け取らないよう先に状態を変える
        _uiState.value = QuizUiState.Loading
        val answered = results.toList()
        viewModelScope.launch {
            val transition = timeAccountRepository.reward(tier, answered)
            val entry = transition.entries.last { it.type == LedgerEntryType.QUIZ_REWARD }
            val repaid = -entry.debtChange
            _uiState.value = QuizUiState.Finished(
                tier = tier,
                correctCount = correctCount,
                questionCount = answered.size,
                earned = entry.balanceChange + repaid,
                repaid = repaid,
                balanceAfter = transition.account.balance,
            )
        }
    }

    private fun answering(index: Int, correctCount: Int): QuizUiState.Answering {
        shownAt = clock.instant()
        return QuizUiState.Answering(
            tier = tier,
            questionNumber = index + 1,
            questionCount = questions.size,
            question = questions[index].present(),
            reward = economy.rewardOf(questions[index]),
            correctCount = correctCount,
            endless = tier.endless,
            answeredCount = results.size,
        )
    }
}
