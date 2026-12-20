package com.makemestudy.feature.quiz

import com.makemestudy.core.domain.economy.EconomyRules
import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.domain.quiz.wordOrderTokens
import com.makemestudy.core.model.Passage
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.testing.FakeQuestionRepository
import com.makemestudy.core.testing.FakeSpeechSettingsRepository
import com.makemestudy.core.testing.FakeTimeAccountRepository
import com.makemestudy.core.testing.MainDispatcherRule
import com.makemestudy.core.testing.MutableClock
import com.makemestudy.core.testing.sampleQuestion
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class QuizViewModelTest {

    // UnconfinedTestDispatcher なので、viewModelScope.launch の中身はその場で最後まで実行される
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val economy = TimeEconomy(EconomyRules(zone = ZoneId.of("Asia/Tokyo")))
    private val questions = FakeQuestionRepository()
    private val account = FakeTimeAccountRepository(economy = economy)
    private val speech = FakeSpeechSettingsRepository()

    private val clock = MutableClock(Instant.parse("2026-12-11T00:00:00Z"))

    private fun viewModel(tier: RecoveryTier) = QuizViewModel(tier, questions, account, speech, economy, clock)

    private val QuizViewModel.answering get() = uiState.value as QuizUiState.Answering

    private fun QuizViewModel.answer(correct: Boolean) {
        val question = answering.question
        selectChoice(if (correct) question.correctIndex else (question.correctIndex + 1) % question.choices.size)
        next()
    }

    @Test
    fun `さっとは1問で、報酬3分の問題に正解すると3分回復する`() {
        val vm = viewModel(RecoveryTier.SMALL)
        assertEquals(1, vm.answering.questionCount)

        vm.answer(correct = true)

        val finished = vm.uiState.value as QuizUiState.Finished
        assertEquals(1, finished.correctCount)
        assertEquals(3.minutes, finished.earned)
        assertEquals(Duration.ZERO, finished.repaid)
        assertEquals(3.minutes, account.currentAccount.balance)
    }

    @Test
    fun `しっかりは5問で、3問正解なら10分12秒回復する`() {
        val vm = viewModel(RecoveryTier.MEDIUM)
        assertEquals(5, vm.answering.questionCount)

        listOf(true, false, true, false, true).forEach { vm.answer(it) }

        val finished = vm.uiState.value as QuizUiState.Finished
        assertEquals(3, finished.correctCount)
        assertEquals(10.minutes + 12.seconds, finished.earned)
    }

    @Test
    fun `報酬は問題ごとに決まり、3問続けて正解すると4問目から2割のボーナスがつく`() {
        val vm = viewModel(RecoveryTier.LARGE)
        assertEquals(6, vm.answering.questionCount)
        assertEquals(3.minutes, vm.answering.reward)

        repeat(3) { vm.answer(correct = true) }
        assertTrue(vm.answering.streakBonus)
        assertEquals(3.minutes + 36.seconds, vm.answering.reward)
        repeat(3) { vm.answer(correct = true) }

        val finished = vm.uiState.value as QuizUiState.Finished
        // 3分 × 3問 ＋ 3分36秒 × 3問
        assertEquals(19.minutes + 48.seconds, finished.earned)
    }

    @Test
    fun `発音は、日本語から英語の問題では答えるまで聞けない`() {
        fun word(id: String, type: QuestionType, prompt: String, answer: String) = sampleQuestion(id).copy(
            type = type,
            prompt = prompt,
            choices = listOf(answer, "x", "y", "z"),
        )
        questions.questions = listOf(
            word("a", QuestionType.VOCABULARY_EN_JA, "postpone", "延期する"),
            word("b", QuestionType.VOCABULARY_JA_EN, "議題", "agenda"),
            sampleQuestion("c"),
        )
        val vm = viewModel(RecoveryTier.MEDIUM)

        assertEquals("postpone", vm.answering.spokenWord)
        vm.answer(correct = true)

        assertEquals(null, vm.answering.spokenWord)
        vm.selectChoice(0)
        assertEquals("agenda", vm.answering.spokenWord)
        vm.next()

        // 単語以外の問題にはない
        assertEquals(null, vm.answering.spokenWord)
    }

    @Test
    fun `リスニングは2回まで聞き直せて、そのたびに報酬が減る`() {
        questions.questions = List(2) {
            sampleQuestion("l$it").copy(
                type = QuestionType.LISTENING_RESPONSE,
                prompt = "Where is it?",
                choices = listOf("Here.", "Today.", "Yes."),
            )
        }
        val vm = viewModel(RecoveryTier.LISTENING)
        val full = vm.answering.reward
        val seed = vm.answering.voiceSeed

        assertTrue(vm.replay())
        assertTrue(vm.replay())
        assertFalse(vm.replay())
        assertEquals(full * 0.6, vm.answering.reward)
        assertEquals("聞き直しても声は同じ", seed, vm.answering.voiceSeed)

        vm.selectChoice(vm.answering.question.correctIndex)
        assertFalse("答えたあとは回数に入れない", vm.answering.canReplay)
        vm.stop()

        assertEquals(full * 0.6, (vm.uiState.value as QuizUiState.Finished).earned)
    }

    @Test
    fun `リスニング以外は聞き直せない`() {
        val vm = viewModel(RecoveryTier.GRAMMAR)

        assertFalse(vm.replay())
    }

    @Test
    fun `自動の読み上げを切り替えると、次の問題セットでも保たれる`() {
        viewModel(RecoveryTier.WORDS_ENDLESS).setAutoSpeak(true)

        assertTrue(viewModel(RecoveryTier.WORDS_ENDLESS).autoSpeak.value)
    }

    @Test
    fun `本文の訳は、その本文の最後の設問に答えるまで見せない`() {
        fun passageQuestion(passageId: String, number: Int) = sampleQuestion("$passageId-$number").copy(
            type = QuestionType.READING_COMPREHENSION,
            passage = Passage(passageId, level = 1, "Email", "text", questionCount = 2, translation = "訳 $passageId"),
        )
        questions.questions = listOf(passageQuestion("a", 1), passageQuestion("a", 2), passageQuestion("b", 1))
        val vm = viewModel(RecoveryTier.LARGE)

        val shown = List(vm.answering.questionCount) {
            assertEquals(null, vm.answering.passageTranslation)
            vm.selectChoice(0)
            vm.answering.passageTranslation.also { vm.next() }
        }

        assertEquals(listOf(null, "訳 a", "訳 b"), shown)
    }

    private val wordOrder = Question(
        id = "w",
        type = QuestionType.WORD_ORDER,
        level = 1,
        prompt = "私は京都に行ったことがありません。",
        choices = listOf("I", "have", "never", "been", "to", "Kyoto."),
        answerIndex = 0,
        explanation = "",
    )

    /** 並べ替えで、正しい順になるようにシャッフル後の語句を置いていく */
    private fun QuizViewModel.placeInCorrectOrder() {
        val presented = answering.question.choices
        wordOrder.wordOrderTokens().forEach { word -> placeToken(presented.indexOf(word)) }
    }

    @Test
    fun `並べ替えは、すべての語句を置くまで答え合わせできない`() {
        questions.questions = listOf(wordOrder)
        val vm = viewModel(RecoveryTier.SMALL)

        vm.placeToken(0)
        vm.submitOrder()

        assertFalse(vm.answering.isAnswered)
        assertFalse(vm.answering.canSubmitOrder)
        assertEquals(5, vm.answering.remainingTokens.size)
    }

    @Test
    fun `並べ替えは、置いた語句を外して並べ直せる`() {
        questions.questions = listOf(wordOrder)
        val vm = viewModel(RecoveryTier.SMALL)
        val first = vm.answering.question.choices.indexOf("have")

        vm.placeToken(first)
        vm.removeToken(position = 0)
        vm.placeInCorrectOrder()
        vm.submitOrder()

        assertTrue(vm.answering.isCorrect)
        assertEquals(1, vm.answering.correctCount)
    }

    @Test
    fun `並べ替えの順がちがえば不正解`() {
        questions.questions = listOf(wordOrder)
        val vm = viewModel(RecoveryTier.SMALL)
        val presented = vm.answering.question.choices

        wordOrder.wordOrderTokens().reversed().forEach { word -> vm.placeToken(presented.indexOf(word)) }
        vm.submitOrder()

        assertTrue(vm.answering.isAnswered)
        assertFalse(vm.answering.isCorrect)
        assertEquals(listOf(false), questions.recordedAnswers.map { it.correct })
    }

    @Test
    fun `答えた後に別の選択肢を押しても結果は変わらない`() {
        val vm = viewModel(RecoveryTier.SMALL)
        val question = vm.answering.question
        val wrong = (question.correctIndex + 1) % question.choices.size

        vm.selectChoice(wrong)
        vm.selectChoice(question.correctIndex)

        assertFalse(vm.answering.isCorrect)
        assertEquals(wrong, vm.answering.selectedIndex)
        assertEquals(1, questions.recordedAnswers.size)
    }

    @Test
    fun `答える前に次へを押しても進まない`() {
        val vm = viewModel(RecoveryTier.MEDIUM)

        vm.next()

        assertEquals(1, vm.answering.questionNumber)
    }

    @Test
    fun `解答が1問ずつ記録される`() {
        val vm = viewModel(RecoveryTier.MEDIUM)

        listOf(true, false, true, true, true).forEach { vm.answer(it) }

        assertEquals(listOf(true, false, true, true, true), questions.recordedAnswers.map { it.correct })
        assertTrue(questions.recordedAnswers.all { it.tier == RecoveryTier.MEDIUM })
    }

    @Test
    fun `借金があると回復分の一部が返済に回ったことを表示する`() {
        account.setAccount(account.currentAccount.copy(debt = 1.minutes))
        val vm = viewModel(RecoveryTier.SMALL)

        vm.answer(correct = true)

        val finished = vm.uiState.value as QuizUiState.Finished
        assertEquals(3.minutes, finished.earned)
        assertEquals(1.minutes, finished.repaid)
        assertEquals(2.minutes, finished.balanceAfter)
    }

    @Test
    fun `もう一度で新しいセットが始まる`() {
        val vm = viewModel(RecoveryTier.SMALL)
        vm.answer(correct = true)

        vm.start()

        assertEquals(1, vm.answering.questionNumber)
        assertFalse(vm.answering.isAnswered)
    }

    @Test
    fun `問題がなければ NoQuestions になる`() {
        questions.questions = emptyList()

        val vm = viewModel(RecoveryTier.SMALL)

        assertEquals(QuizUiState.NoQuestions, vm.uiState.value)
    }

    @Test
    fun `答えるまでの時間を記録する`() {
        val vm = viewModel(RecoveryTier.SMALL)
        clock.advance(7.seconds)

        vm.answer(correct = true)

        assertEquals(7.seconds, questions.recordedAnswers.single().responseTime)
    }

    @Test
    fun `単語の「わからない」は不正解として記録し、答えを見せる`() {
        questions.questions = List(10) { word("w$it") }
        val vm = viewModel(RecoveryTier.WORDS)
        assertTrue(vm.answering.canGiveUp)

        vm.giveUp()

        val state = vm.answering
        assertTrue(state.gaveUp)
        assertEquals(false, state.result)
        assertEquals(null, state.selectedIndex)
        assertFalse(questions.recordedAnswers.single().correct)
        // 答えたあとは選べない
        vm.selectChoice(state.question.correctIndex)
        assertEquals(false, vm.answering.result)
    }

    @Test
    fun `単語以外では「わからない」は使えない`() {
        val vm = viewModel(RecoveryTier.SMALL)

        assertFalse(vm.answering.canGiveUp)
        vm.giveUp()
        assertEquals(null, vm.answering.result)
    }

    private fun word(id: String) = Question(
        id = id,
        type = QuestionType.VOCABULARY_EN_JA,
        level = 1,
        prompt = "word $id",
        choices = listOf("a", "b", "c", "d"),
        answerIndex = 0,
        explanation = "",
    )

    private fun translation(id: String) = Question(
        id = "$id~ja-en",
        type = QuestionType.TRANSLATION_JA_EN,
        level = 1,
        prompt = "私は京都に行ったことがありません。",
        choices = listOf("I have never been to Kyoto."),
        answerIndex = 0,
        explanation = "",
    )

    @Test
    fun `英訳は、訳を書いてから答え合わせし、10点満点で採点する`() {
        questions.questions = List(3) { translation("s$it") }
        val vm = viewModel(RecoveryTier.TRANSLATION)
        assertEquals(3, vm.answering.questionCount)

        // ほとんど書いていなければ答え合わせできない
        vm.updateTranslation("I")
        assertFalse(vm.answering.canCheckTranslation)
        vm.checkTranslation()
        assertFalse(vm.answering.revealed)

        vm.updateTranslation("I have never visited Kyoto.")
        vm.checkTranslation()
        assertTrue(vm.answering.revealed)
        assertTrue(vm.answering.canScore)
        assertFalse(vm.answering.canGiveUp)
        // 模範訳を見たあとは書き直せない
        vm.updateTranslation("I have never been to Kyoto.")
        assertEquals("I have never visited Kyoto.", vm.answering.written)

        // 点を選ぶまでは次へ進めない
        vm.next()
        assertEquals(1, vm.answering.questionNumber)
        // 次へ進むまでは選び直せて、記録もしない
        vm.selectScore(11)
        assertEquals(null, vm.answering.score)
        vm.selectScore(9)
        vm.selectScore(5)
        assertTrue(questions.recordedAnswers.isEmpty())
        vm.next()

        assertEquals(2, vm.answering.questionNumber)
        assertEquals(null, vm.answering.score)
        val recorded = questions.recordedAnswers.single()
        assertEquals(5, recorded.score)
        assertFalse(recorded.correct)
    }

    @Test
    fun `英訳和訳は、点を選んだところで終わると、その文も数える`() {
        questions.questions = List(5) { translation("s$it") }
        val vm = viewModel(RecoveryTier.TRANSLATION)
        assertFalse(vm.answering.canStop)
        vm.updateTranslation("I have never visited Kyoto.")
        vm.checkTranslation()
        vm.selectScore(8)

        vm.stop()

        val finished = vm.uiState.value as QuizUiState.Finished
        assertEquals(1, finished.questionCount)
        assertEquals(8.0, finished.averageScore!!, 0.0)
        assertEquals(8, questions.recordedAnswers.single().score)
        assertTrue(questions.recordedAnswers.single().correct)
    }

    @Test
    fun `英訳和訳は、点に関係なく書けば満額、書かずに答えを見ると不正解の分だけ`() {
        questions.questions = List(3) { translation("s$it") }
        val vm = viewModel(RecoveryTier.TRANSLATION)
        val reward = vm.answering.reward

        repeat(2) { i ->
            vm.updateTranslation("I have never visited Kyoto.")
            vm.checkTranslation()
            vm.selectScore(if (i == 0) 10 else 2)
            vm.next()
        }
        vm.giveUp()
        assertTrue(vm.answering.gaveUp)
        vm.next()

        val finished = vm.uiState.value as QuizUiState.Finished
        assertEquals(1, finished.correctCount)
        assertEquals(6.0, finished.averageScore!!, 0.0)
        // 満額2問 ＋ 不正解の2割1問（ボーナスなし）
        assertEquals(reward * 2 + reward * 20 / 100, finished.earned)
        assertEquals(listOf(true, false, false), questions.recordedAnswers.map { it.correct })
    }

    @Test
    fun `好きなだけは、用意した問題を出し切っても続きを出す`() {
        questions.questions = List(25) { word("w$it") }
        val vm = viewModel(RecoveryTier.WORDS_ENDLESS)

        repeat(12) { vm.answer(correct = true) }

        val state = vm.answering
        assertEquals(13, state.questionNumber)
        assertFalse(state.isLastQuestion)
        // 同じ回に同じ単語は出さない
        assertEquals(12, questions.recordedAnswers.map { it.questionId }.toSet().size)
    }

    @Test
    fun `好きなだけは、終わったところまでの時間をもらえる`() {
        questions.questions = List(25) { word("w$it") }
        val vm = viewModel(RecoveryTier.WORDS_ENDLESS)
        assertFalse(vm.answering.canStop)

        repeat(3) { vm.answer(correct = true) }
        assertTrue(vm.answering.canStop)
        vm.stop()

        val finished = vm.uiState.value as QuizUiState.Finished
        assertEquals(3, finished.questionCount)
        assertEquals(3, finished.correctCount)
        assertTrue(finished.earned > Duration.ZERO)
    }

    @Test
    fun `好きなだけで出す問題がなくなったら終わる`() {
        questions.questions = List(3) { word("w$it") }
        val vm = viewModel(RecoveryTier.WORDS_ENDLESS)

        repeat(3) { vm.answer(correct = true) }

        assertEquals(3, (vm.uiState.value as QuizUiState.Finished).questionCount)
    }

    @Test
    fun `長文は設問の途中でもやめて受け取れる`() {
        questions.questions = List(6) { sampleQuestion("q$it") }
        val vm = viewModel(RecoveryTier.READING)
        vm.answer(correct = true)
        vm.stop()

        val finished = vm.uiState.value as QuizUiState.Finished
        assertEquals(1, finished.questionCount)
        assertEquals(3.minutes, finished.earned)
    }

    @Test
    fun `決まった数の回では途中で受け取れない`() {
        val vm = viewModel(RecoveryTier.MEDIUM)
        vm.answer(correct = true)

        assertFalse(vm.answering.canStop)
        vm.stop()
        assertTrue(vm.uiState.value is QuizUiState.Answering)
    }

    @Test
    fun `正解した問題を勘で当たったと申告でき、取り消しもできる。もらえる時間は変わらない`() {
        val vm = viewModel(RecoveryTier.GRAMMAR)

        repeat(2) {
            vm.selectChoice(vm.answering.question.correctIndex)
            vm.toggleGuessed()
            vm.next()
        }
        vm.selectChoice(vm.answering.question.correctIndex)
        vm.toggleGuessed()
        vm.toggleGuessed()
        assertFalse(vm.answering.guessed)
        vm.next()
        assertTrue("勘でも連続正解に数える", vm.answering.streakBonus)
        vm.stop()

        assertEquals(listOf(true, true, false), questions.recordedAnswers.map { it.guessed })
        assertTrue(questions.recordedAnswers.all { it.correct })
        val finished = vm.uiState.value as QuizUiState.Finished
        assertEquals(3, finished.correctCount)
        assertEquals(2, finished.guessedCount)
        assertEquals(9.minutes, finished.earned)
    }

    @Test
    fun `答える前と、まちがえた問題では、勘の申告はできない`() {
        val vm = viewModel(RecoveryTier.GRAMMAR)
        vm.toggleGuessed()
        assertFalse(vm.answering.guessed)

        vm.selectChoice((vm.answering.question.correctIndex + 1) % 4)
        vm.toggleGuessed()

        assertFalse(vm.answering.guessed)
        assertFalse(questions.recordedAnswers.single().guessed)
    }
}
