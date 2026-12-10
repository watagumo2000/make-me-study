package com.makemestudy.core.testing

import com.makemestudy.core.data.repository.QuestionRepository
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
import com.makemestudy.core.model.RecoveryTier

/** 決まった問題を先頭から順に返す偽物のリポジトリ */
class FakeQuestionRepository(var questions: List<Question> = List(10) { sampleQuestion("q$it") }) :
    QuestionRepository {

    data class RecordedAnswer(val questionId: String, val correct: Boolean, val tier: RecoveryTier)

    val recordedAnswers = mutableListOf<RecordedAnswer>()

    override suspend fun pickQuestions(count: Int): List<Question> = questions.take(count)

    override suspend fun recordAnswer(questionId: String, correct: Boolean, tier: RecoveryTier) {
        recordedAnswers += RecordedAnswer(questionId, correct, tier)
    }
}

fun sampleQuestion(id: String) = Question(
    id = id,
    type = QuestionType.SENTENCE_COMPLETION,
    level = 1,
    prompt = "She _____ to school every day. ($id)",
    choices = listOf("goes", "go", "going", "gone"),
    answerIndex = 0,
    explanation = "3人称単数の現在形",
)
