package com.makemestudy.feature.quiz

import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.testing.FakeQuestionRepository
import com.makemestudy.core.testing.FakeTimeAccountRepository
import com.makemestudy.core.testing.MainDispatcherRule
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

    private val questions = FakeQuestionRepository()
    private val account = FakeTimeAccountRepository()

    private fun viewModel(tier: RecoveryTier) = QuizViewModel(tier, questions, account)

    private val QuizViewModel.answering get() = uiState.value as QuizUiState.Answering

    private fun QuizViewModel.answer(correct: Boolean) {
        val question = answering.question
        selectChoice(if (correct) question.correctIndex else (question.correctIndex + 1) % question.choices.size)
        next()
    }

    @Test
    fun `小回復は1問で、正解すると3分回復する`() {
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
    fun `中回復は5問で、3問正解なら10分12秒回復する`() {
        val vm = viewModel(RecoveryTier.MEDIUM)
        assertEquals(5, vm.answering.questionCount)

        listOf(true, false, true, false, true).forEach { vm.answer(it) }

        val finished = vm.uiState.value as QuizUiState.Finished
        assertEquals(3, finished.correctCount)
        assertEquals(10.minutes + 12.seconds, finished.earned)
    }

    @Test
    fun `大回復は本文2つ分の6問で、全問正解なら60分回復する`() {
        val vm = viewModel(RecoveryTier.LARGE)
        assertEquals(6, vm.answering.questionCount)

        repeat(6) { vm.answer(correct = true) }

        val finished = vm.uiState.value as QuizUiState.Finished
        // 50分を6問で分けて（1問8分20秒）、全問正解のボーナス10分
        assertEquals(60.minutes, finished.earned)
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
}
