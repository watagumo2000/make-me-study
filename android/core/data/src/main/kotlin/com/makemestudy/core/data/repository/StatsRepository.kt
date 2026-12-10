package com.makemestudy.core.data.repository

import com.makemestudy.core.data.database.AnswerDao
import com.makemestudy.core.data.database.TimeAccountDao
import com.makemestudy.core.data.database.toModel
import com.makemestudy.core.data.question.QuestionSource
import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.domain.stats.StudyStatsCalculator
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
                // 問題の分野（tags）は同梱データから（1回読んだらメモリに残る）
                val tagsByQuestion = questionSource.allQuestions().associate { it.id to it.tags }
                calculator.calculate(
                    answers = answers.map { it.toModel() },
                    tagsByQuestion = tagsByQuestion,
                    ledger = ledger.map { it.toModel() },
                    now = clock.instant(),
                )
            }
        }
}
