package com.makemestudy.core.testing

import com.makemestudy.core.data.repository.QuestionRepository
import com.makemestudy.core.domain.quiz.QuizFormat
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
import com.makemestudy.core.model.RecoveryTier
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** 決まった問題を先頭から順に返す偽物のリポジトリ。数は本物と同じ（じっくりは本文2つ × 設問3つ = 6問とみなす） */
class FakeQuestionRepository(var questions: List<Question> = List(10) { sampleQuestion("q$it") }) :
    QuestionRepository {

    data class RecordedAnswer(
        val questionId: String,
        val correct: Boolean,
        val tier: RecoveryTier,
        val responseTime: Duration? = null,
    )

    val recordedAnswers = mutableListOf<RecordedAnswer>()

    override suspend fun pickQuestions(tier: RecoveryTier, exclude: Set<String>): List<Question> {
        val candidates = questions.filter { it.id !in exclude }
        return when (val format = QuizFormat.of(tier)) {
            is QuizFormat.SingleQuestions -> candidates.take(format.count)
            is QuizFormat.Words -> candidates.take(format.count)
            is QuizFormat.Passages -> candidates.take(format.passageCount * 3)
            is QuizFormat.Translations -> candidates.take(format.count)
        }
    }

    var estimates: Map<RecoveryTier, Duration> = mapOf(
        RecoveryTier.SMALL to 3.minutes,
        RecoveryTier.MEDIUM to 18.minutes,
        RecoveryTier.LARGE to 60.minutes,
        RecoveryTier.WORDS to 24.minutes,
        RecoveryTier.WORDS_ENDLESS to 2.minutes,
        RecoveryTier.TRANSLATION to 30.minutes,
    )

    override suspend fun estimatedRewards(): Map<RecoveryTier, Duration> = estimates

    override suspend fun recordAnswer(
        questionId: String,
        correct: Boolean,
        tier: RecoveryTier,
        responseTime: Duration?,
    ) {
        recordedAnswers += RecordedAnswer(questionId, correct, tier, responseTime)
    }
}

fun sampleQuestion(id: String) = Question(
    id = id,
    type = QuestionType.SENTENCE_COMPLETION,
    level = 1,
    // 問題文が10語：解く時間の目安18秒 → 報酬3分
    prompt = "She _____ to school by bus every morning, too. ($id)",
    choices = listOf("goes", "go", "going", "gone"),
    answerIndex = 0,
    explanation = "3人称単数の現在形",
)
