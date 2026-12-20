package com.makemestudy.core.data.repository

import com.makemestudy.core.data.database.AnswerDao
import com.makemestudy.core.data.database.toEntity
import com.makemestudy.core.data.database.toModel
import com.makemestudy.core.data.question.QuestionSource
import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.domain.quiz.MemoryPlan
import com.makemestudy.core.domain.quiz.QuestionIds
import com.makemestudy.core.domain.quiz.QuestionPicker
import com.makemestudy.core.domain.quiz.QuizFormat
import com.makemestudy.core.domain.quiz.SkillLevelCalculator
import com.makemestudy.core.domain.quiz.SkillRating
import com.makemestudy.core.domain.quiz.VocabularySchedule
import com.makemestudy.core.domain.quiz.WordMemory
import com.makemestudy.core.model.AnswerRecord
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionHistory
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.model.Skill
import com.makemestudy.core.model.SkillLevel
import java.time.Clock
import javax.inject.Inject
import kotlin.time.Duration

/** 出題と解答の記録 */
interface QuestionRepository {
    /** [tier]（回復の種類）に合わせて、次に出す問題を選ぶ（出し方は [QuizFormat]）。難しさは分野ごとの実力に合わせる */
    suspend fun pickQuestions(tier: RecoveryTier): List<Question> = pickQuestions(tier, exclude = emptySet())

    /** [exclude] の問題（「好きなだけ」で、この回にもう出した問題）を除いて選ぶ */
    suspend fun pickQuestions(tier: RecoveryTier, exclude: Set<String>): List<Question>

    /**
     * 答えを記録する。[responseTime] は問題が出てから答えるまでの時間（単語の覚え具合に使う）。
     * [score] は英訳・和訳の採点（1〜10点）
     *
     * @return 記録の id（[setGuessed] で使う）
     */
    suspend fun recordAnswer(
        questionId: String,
        correct: Boolean,
        tier: RecoveryTier,
        responseTime: Duration? = null,
        score: Int? = null,
    ): Long

    /** 記録した解答 [answerId] が、勘で当たったものかどうかを変える */
    suspend fun setGuessed(answerId: Long, guessed: Boolean)

    /** 回復メニューの種類ごとに、1問正解するともらえる時間の目安。出せる問題がない種類は含まない */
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

    override suspend fun pickQuestions(tier: RecoveryTier, exclude: Set<String>): List<Question> {
        // 解答の記録から、問題ごとの履歴（復習の予定に使う）と分野ごとの実力値を作る
        val answers = answerDao.getAll().map { it.toModel() }
        val history = QuestionHistory.fromAnswers(answers)
        val questions = source.allQuestions()
        val ratings = skillLevels(questions, answers).mapValues { it.value.rating }
        val now = clock.instant()
        // 単語の表と裏（英→日 と 日→英）は、同じ回に出すと答えがわかってしまうので、片方を出したらもう片方は出さない
        val excludedBases = exclude.map(QuestionIds::baseIdOf).toSet()
        val candidates = questions.filter { it.id !in exclude && QuestionIds.baseIdOf(it.id) !in excludedBases }
        return when (val format = QuizFormat.of(tier)) {
            is QuizFormat.SingleQuestions -> picker.pick(candidates, history, format.count, ratings, now)
            is QuizFormat.Words -> {
                val memories = memories(questions, answers, Skill.VOCABULARY, MemoryPlan.WORDS)
                picker.pickWords(candidates, memories, history, format.count, ratings, now)
            }
            is QuizFormat.Listening -> picker.pickListening(candidates, history, format.count, ratings, now)
            is QuizFormat.Passages -> picker.pickPassages(candidates, history, format.passageCount, ratings, now)
            is QuizFormat.Translations -> {
                val memories = memories(questions, answers, Skill.TRANSLATION, MemoryPlan.TRANSLATION)
                picker.pickTranslations(candidates, memories, history, format.count, ratings, now)
            }
        }
    }

    private fun memories(
        questions: List<Question>,
        answers: List<AnswerRecord>,
        skill: Skill,
        plan: MemoryPlan,
    ): Map<String, WordMemory> {
        val ids = questions.filter { it.type.skill == skill }.map { it.id }.toSet()
        return VocabularySchedule.memories(answers, ids, plan)
    }

    override suspend fun recordAnswer(
        questionId: String,
        correct: Boolean,
        tier: RecoveryTier,
        responseTime: Duration?,
        score: Int?,
    ): Long = answerDao.insert(AnswerRecord(questionId, clock.instant(), correct, tier, responseTime, score).toEntity())

    override suspend fun setGuessed(answerId: Long, guessed: Boolean) = answerDao.setGuessed(answerId, guessed)

    override suspend fun estimatedRewards(): Map<RecoveryTier, Duration> {
        val questions = source.allQuestions()
        val levels = skillLevels(questions, answerDao.getAll().map { it.toModel() })
        // 今の実力で出る問題だけで見積もる（実力が上がると難しい問題が増え、報酬も増える）
        val pool = questions.filter { SkillRating.isWithinReach(levels.getValue(it.type.skill).rating, it.level) }
        return RecoveryTier.menu.mapNotNull { tier ->
            QuizFormat.estimatedRewardPerQuestion(tier, pool, economy)?.let { tier to it }
        }.toMap()
    }

    private fun skillLevels(questions: List<Question>, answers: List<AnswerRecord>): Map<Skill, SkillLevel> =
        skillLevelCalculator.calculate(answers = answers, questions = questions.associateBy { it.id })
}
