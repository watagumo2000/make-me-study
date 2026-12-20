package com.makemestudy.core.data.repository

import com.makemestudy.core.data.database.AnswerDao
import com.makemestudy.core.data.database.TimeAccountDao
import com.makemestudy.core.data.database.toModel
import com.makemestudy.core.data.question.QuestionSource
import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.domain.quiz.MemoryPlan
import com.makemestudy.core.domain.quiz.ReviewSchedule
import com.makemestudy.core.domain.quiz.SkillLevelCalculator
import com.makemestudy.core.domain.quiz.VocabularySchedule
import com.makemestudy.core.domain.stats.StudyStatsCalculator
import com.makemestudy.core.model.AnswerRecord
import com.makemestudy.core.model.QuestionHistory
import com.makemestudy.core.model.ReviewStats
import com.makemestudy.core.model.Skill
import com.makemestudy.core.model.StudyStats
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** 学習の統計 */
interface StatsRepository {
    /** 統計。問題に答えたり時間を使ったりするたびに、新しい値が流れてくる */
    val stats: Flow<StudyStats>
}

internal class DefaultStatsRepository @Inject constructor(
    private val answerDao: AnswerDao,
    private val timeAccountDao: TimeAccountDao,
    private val questionSource: QuestionSource,
    private val calculator: StudyStatsCalculator,
    private val skillLevelCalculator: SkillLevelCalculator,
    private val economy: TimeEconomy,
    private val clock: Clock,
) : StatsRepository {

    override val stats: Flow<StudyStats>
        get() {
            // 家計簿は、直近の日々の分だけ読む（使用時間は30秒ごとに1行なので、全件だと多くなる）
            val today = economy.logicalDayOf(clock.instant())
            val since = economy.startOf(today.minusDays(StudyStatsCalculator.DEFAULT_RECENT_DAYS - 1L))
            return combine(
                answerDao.observeAll(),
                timeAccountDao.observeEntriesSince(since.toEpochMilli()),
            ) { answers, ledger ->
                // 問題データは1回読んだらメモリに残る
                val questions = questionSource.allQuestions()
                val records = answers.map { it.toModel() }
                val stats = calculator.calculate(
                    answers = records,
                    tagsByQuestion = questions.associate { it.id to it.tags },
                    ledger = ledger.map { it.toModel() },
                    now = clock.instant(),
                )
                val skillLevels = skillLevelCalculator.calculate(records, questions.associateBy { it.id })
                val idsBySkill = questions.groupBy({ it.type.skill }, { it.id }).mapValues { it.value.toSet() }
                fun idsOf(skill: Skill) = idsBySkill[skill].orEmpty()
                stats.copy(
                    skillLevels = skillLevels.values.sortedBy { it.skill },
                    // 英訳・和訳は、予定の決め方が単語と同じなので別に数えて足す
                    review = reviewStats(records, idsOf(Skill.GRAMMAR), ReviewSchedule.GRAMMAR) +
                        reviewStats(records, idsOf(Skill.READING), ReviewSchedule.READING) +
                        reviewStats(records, idsOf(Skill.LISTENING), ReviewSchedule.LISTENING) +
                        memoryStats(records, idsOf(Skill.TRANSLATION), MemoryPlan.TRANSLATION),
                    vocabulary = memoryStats(records, idsOf(Skill.VOCABULARY), MemoryPlan.WORDS),
                )
            }
        }

    /** 単語と英訳・和訳（[VocabularySchedule] で予定を決める問題）の状況 */
    private fun memoryStats(records: List<AnswerRecord>, questionIds: Set<String>, plan: MemoryPlan): ReviewStats {
        val memories = VocabularySchedule.memories(records, questionIds, plan).values
        val now = clock.instant()
        val memorized = memories.count { it.isMemorized }
        return ReviewStats(
            due = memories.count { it.isDue(now) },
            learning = memories.size - memorized,
            memorized = memorized,
            total = questionIds.size,
        )
    }

    /** 問題データにない問題（パックの入れ替えで消えた問題）の記録は数えない */
    private fun reviewStats(
        records: List<AnswerRecord>,
        questionIds: Set<String>,
        schedule: ReviewSchedule,
    ): ReviewStats {
        val histories = QuestionHistory.fromAnswers(records).filterKeys { it in questionIds }.values
        val now = clock.instant()
        val memorized = histories.count(schedule::isMemorized)
        return ReviewStats(
            due = histories.count { schedule.isDue(it, now) },
            learning = histories.size - memorized,
            memorized = memorized,
            total = questionIds.size,
        )
    }
}
