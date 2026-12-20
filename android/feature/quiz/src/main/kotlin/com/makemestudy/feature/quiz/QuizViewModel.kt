package com.makemestudy.feature.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.makemestudy.core.data.repository.QuestionRepository
import com.makemestudy.core.data.repository.SpeechSettingsRepository
import com.makemestudy.core.data.repository.TimeAccountRepository
import com.makemestudy.core.domain.economy.AnsweredQuestion
import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.domain.quiz.TranslationScore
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
import kotlin.random.Random
import kotlin.time.toKotlinDuration
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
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
    private val speechSettings: SpeechSettingsRepository,
    private val economy: TimeEconomy,
    private val clock: Clock,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(tier: RecoveryTier): QuizViewModel
    }

    private val _uiState = MutableStateFlow<QuizUiState>(QuizUiState.Loading)
    val uiState: StateFlow<QuizUiState> = _uiState.asStateFlow()

    /** 単語の発音を自動で読み上げるか */
    val autoSpeak: StateFlow<Boolean> =
        speechSettings.autoSpeak.stateIn(viewModelScope, SharingStarted.Eagerly, initialValue = false)

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { speechSettings.setAutoSpeak(enabled) }
    }

    private var questions: List<Question> = emptyList()

    /** 答えた問題と結果。最後にまとめて報酬を計算する */
    private val results = mutableListOf<AnsweredQuestion>()

    /** 英訳・和訳でつけた点。結果の画面に平均を出す */
    private val scores = mutableListOf<Int>()

    /** 「勘で当たった」と申告した数。結果の画面に出す */
    private var guessedCount = 0

    /** 最後に記録した解答の id と、記録の書き込み（[write]） */
    private var answerId: Long? = null
    private var pendingWrite: Job? = null

    /** 今の問題を出した時刻。答えるまでの時間を測る（単語の覚え具合に使う） */
    private var shownAt: Instant = clock.instant()

    init {
        start()
    }

    /** 新しい問題セットを読み込んで始める（「もう一度」でも使う） */
    fun start() {
        _uiState.value = QuizUiState.Loading
        results.clear()
        scores.clear()
        guessedCount = 0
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
     * 単語・リスニング・英訳・和訳の「わからない」。当てずっぽうで正解して「覚えた」と記録されないよう、不正解として答えを見せる。
     * 英訳・和訳では、訳を書かずに模範訳を見ることになるので、報酬も不正解と同じ
     */
    fun giveUp() {
        val state = _uiState.value as? QuizUiState.Answering ?: return
        if (state.isAnswered || !state.canGiveUp) return
        complete(state.copy(gaveUp = true), correct = false)
    }

    /**
     * リスニング：答える前に、もう一度聞く。本番は1回しか聞けないので、回数を限り、報酬を減らす。
     *
     * @return 聞き直せるなら true（読み上げは画面の側で行う）
     */
    fun replay(): Boolean {
        val state = _uiState.value as? QuizUiState.Answering ?: return false
        if (!state.canReplay) return false
        val replays = state.replays + 1
        _uiState.value = state.copy(
            replays = replays,
            reward = economy.nextRewardOf(state.question.question, results, replays),
        )
        return true
    }

    /** 英訳・和訳：書いている訳を変える */
    fun updateTranslation(text: String) {
        val state = _uiState.value as? QuizUiState.Answering ?: return
        if (!state.isTranslation || state.revealed || state.isAnswered) return
        _uiState.value = state.copy(written = text)
    }

    /** 英訳・和訳：書いた訳の答え合わせ（模範訳を見せる）。このあと10点満点で採点する（[selectScore]） */
    fun checkTranslation() {
        val state = _uiState.value as? QuizUiState.Answering ?: return
        if (!state.canCheckTranslation) return
        _uiState.value = state.copy(revealed = true)
    }

    /**
     * 英訳・和訳：10点満点の点を選ぶ（自分でつけるか、Claude につけてもらった点）。
     * 押しまちがえても選び直せるよう、次へ進む（[next]）か終わる（[stop]）までは記録しない
     */
    fun selectScore(score: Int) {
        val state = _uiState.value as? QuizUiState.Answering ?: return
        if (!state.canScore || score !in TranslationScore.MIN..TranslationScore.MAX) return
        _uiState.value = state.copy(score = score)
    }

    /**
     * 選んだ点があれば記録する。点は復習の予定（低い文ほど早くまた出る）と実力に使う。
     * 訳を書いて答え合わせしたので、時間は点に関係なく満額もらえる（TranslationAttempt）
     */
    private fun submitScore(state: QuizUiState.Answering): QuizUiState.Answering {
        val score = state.score
        if (score == null || !state.canSubmitScore) return state
        scores += score
        return complete(state, correct = TranslationScore.isPass(score), fullReward = true)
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
    private fun complete(
        state: QuizUiState.Answering,
        correct: Boolean,
        fullReward: Boolean = correct,
    ): QuizUiState.Answering {
        val completed = state.copy(
            result = correct,
            correctCount = state.correctCount + if (correct) 1 else 0,
        )
        _uiState.value = completed
        results += AnsweredQuestion(state.question.question, correct = fullReward, replays = state.replays)
        val responseTime = Duration.between(shownAt, clock.instant()).toKotlinDuration()
        write {
            answerId =
                questionRepository.recordAnswer(state.question.question.id, correct, tier, responseTime, state.score)
        }
        return completed
    }

    /**
     * 正解した問題を「勘で当たった」と申告する（もう一度押すと取り消す）。
     * 復習の予定と実力の計算では、まちがいと同じに扱う。正直に申告すると損をする、とならないよう、時間は変えない
     */
    fun toggleGuessed() {
        val state = _uiState.value as? QuizUiState.Answering ?: return
        if (!state.canReportGuess) return
        val guessed = !state.guessed
        _uiState.value = state.copy(guessed = guessed)
        write { answerId?.let { questionRepository.setGuessed(it, guessed) } }
    }

    /** 解答の記録を、呼んだ順に1つずつ書き込む（申告は、その解答の記録が終わってから書く） */
    private fun write(block: suspend () -> Unit) {
        val previous = pendingWrite
        pendingWrite = viewModelScope.launch {
            previous?.join()
            block()
        }
    }

    /**
     * 次の問題へ。最後の問題なら報酬を受け取って結果を出す。
     * 「好きなだけ」なら、用意した問題を出し切ったら続きを選ぶ（出す問題がなくなったら終わる）
     */
    fun next() {
        val state = submitScore(_uiState.value as? QuizUiState.Answering ?: return)
        if (!state.isAnswered) return
        if (state.guessed) guessedCount++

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
            // 今の解答と申告を、続きの選び方に反映させる
            pendingWrite?.join()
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
        if (state.guessed) guessedCount++
        finish(submitScore(state).correctCount)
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
                averageScore = scores.takeIf { it.isNotEmpty() }?.average(),
                guessedCount = guessedCount,
            )
        }
    }

    private fun answering(index: Int, correctCount: Int): QuizUiState.Answering {
        shownAt = clock.instant()
        val passageId = questions[index].passage?.id
        return QuizUiState.Answering(
            tier = tier,
            questionNumber = index + 1,
            questionCount = questions.size,
            question = questions[index].present(),
            reward = economy.nextRewardOf(questions[index], results),
            streakBonus = economy.hasStreakBonus(results),
            correctCount = correctCount,
            endless = tier.endless,
            answeredCount = results.size,
            maxReplays = economy.maxReplays,
            voiceSeed = Random.nextInt(),
            lastOfPassage = passageId == null || questions.getOrNull(index + 1)?.passage?.id != passageId,
        )
    }
}
