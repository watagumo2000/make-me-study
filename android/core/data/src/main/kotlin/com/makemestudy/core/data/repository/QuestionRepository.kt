package com.makemestudy.core.data.repository

import com.makemestudy.core.data.database.AnswerDao
import com.makemestudy.core.data.database.toEntity
import com.makemestudy.core.data.question.QuestionSource
import com.makemestudy.core.domain.quiz.QuestionPicker
import com.makemestudy.core.model.AnswerRecord
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionHistory
import com.makemestudy.core.model.RecoveryTier
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

/** 出題と解答の記録 */
interface QuestionRepository {
    /** 次に出す問題を [count] 問選ぶ */
    suspend fun pickQuestions(count: Int): List<Question>

    suspend fun recordAnswer(questionId: String, correct: Boolean, tier: RecoveryTier)
}

internal class DefaultQuestionRepository @Inject constructor(
    private val source: QuestionSource,
    private val answerDao: AnswerDao,
    private val picker: QuestionPicker,
    private val clock: Clock,
) : QuestionRepository {

    override suspend fun pickQuestions(count: Int): List<Question> {
        val history = answerDao.getHistory().associate { row ->
            row.questionId to QuestionHistory(
                questionId = row.questionId,
                attempts = row.attempts,
                correctCount = row.correctCount,
                lastAnsweredAt = Instant.ofEpochMilli(row.lastAnsweredAtMs),
                lastCorrect = row.lastCorrect,
            )
        }
        return picker.pick(source.allQuestions(), history, count, CURRENT_MAX_LEVEL, clock.instant())
    }

    override suspend fun recordAnswer(questionId: String, correct: Boolean, tier: RecoveryTier) {
        answerDao.insert(AnswerRecord(questionId, clock.instant(), correct, tier).toEntity())
    }

    private companion object {
        /** フェーズ1は中3〜英検準2級レベルまで。フェーズ3で正答率に合わせて自動で上げる */
        const val CURRENT_MAX_LEVEL = 2
    }
}
