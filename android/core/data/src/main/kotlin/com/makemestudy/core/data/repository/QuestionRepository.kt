package com.makemestudy.core.data.repository

import com.makemestudy.core.data.database.AnswerDao
import com.makemestudy.core.data.database.toEntity
import com.makemestudy.core.data.database.toModel
import com.makemestudy.core.data.question.QuestionSource
import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.domain.quiz.QuestionPicker
import com.makemestudy.core.domain.quiz.QuizFormat
import com.makemestudy.core.domain.quiz.SkillLevelCalculator
import com.makemestudy.core.domain.quiz.SkillRating
import com.makemestudy.core.model.AnswerRecord
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionHistory
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.model.Skill
import com.makemestudy.core.model.SkillLevel
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlin.time.Duration

/** 出題と解答の記録 */
interface QuestionRepository {
    /** [tier]（回復の種類）に合わせて、次に出す問題を選ぶ（出し方は [QuizFormat]）。難しさは分野ごとの実力に合わせる */
    suspend fun pickQuestions(tier: RecoveryTier): List<Question>

    suspend fun recordAnswer(questionId: String, correct: Boolean, tier: RecoveryTier)

    /** 回復メニューの量ごとに、全問正解でもらえる時間の目安。出せる問題がない量は含まない */
    suspend fun estimatedRewards(): Map<RecoveryTier, Duration>
}

internal class DefaultQuestionRepository @Inject constructor(
    private val source: QuestionSource,
    private val answerDao: AnswerDao,
    private val picker: QuestionPicker,
    private val skillLevelCalculator: SkillLevelCalculator,
    private val economy: TimeEconomy,
    private val clock: Clock,
) : QuestionRepository {

    override suspend fun pickQuestions(tier: RecoveryTier): List<Question> {
        val history = answerDao.getHistory().associate { row ->
            row.questionId to QuestionHistory(
                questionId = row.questionId,
                attempts = row.attempts,
                correctCount = row.correctCount,
                lastAnsweredAt = Instant.ofEpochMilli(row.lastAnsweredAtMs),
                lastCorrect = row.lastCorrect,
            )
        }
        val questions = source.allQuestions()
        val ratings = skillLevels(questions).mapValues { it.value.rating }
        val now = clock.instant()
        return when (val format = QuizFormat.of(tier)) {
            is QuizFormat.SingleQuestions -> picker.pick(questions, history, format.count, ratings, now)
            is QuizFormat.Passages -> picker.pickPassages(questions, history, format.passageCount, ratings, now)
        }
    }

    override suspend fun recordAnswer(questionId: String, correct: Boolean, tier: RecoveryTier) {
        answerDao.insert(AnswerRecord(questionId, clock.instant(), correct, tier).toEntity())
    }

    override suspend fun estimatedRewards(): Map<RecoveryTier, Duration> {
        val questions = source.allQuestions()
        val levels = skillLevels(questions)
        // 今の実力で出る問題だけで見積もる（実力が上がると難しい問題が増え、報酬も増える）
        val pool = questions.filter { SkillRating.isWithinReach(levels.getValue(it.type.skill).rating, it.level) }
        return RecoveryTier.entries.mapNotNull { tier ->
            QuizFormat.of(tier).estimatedPerfectReward(pool, economy)?.let { tier to it }
        }.toMap()
    }

    private suspend fun skillLevels(questions: List<Question>): Map<Skill, SkillLevel> = skillLevelCalculator.calculate(
        answers = answerDao.getAll().map { it.toModel() },
        questions = questions.associateBy { it.id },
    )
}
