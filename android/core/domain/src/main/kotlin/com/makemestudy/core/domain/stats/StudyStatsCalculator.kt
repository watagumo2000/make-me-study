package com.makemestudy.core.domain.stats

import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.model.AnswerRecord
import com.makemestudy.core.model.DayStats
import com.makemestudy.core.model.LedgerEntry
import com.makemestudy.core.model.LedgerEntryType
import com.makemestudy.core.model.StudyStats
import com.makemestudy.core.model.TagStats
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlin.time.Duration

/**
 * 解答の記録と家計簿から、学習の統計を計算する。
 * [com.makemestudy.core.domain.economy.TimeEconomy] と同じく、入力だけから結果が決まる純粋な計算。
 */
class StudyStatsCalculator @Inject constructor(private val economy: TimeEconomy) {

    /**
     * @param tagsByQuestion 問題 ID → その問題の分野
     * @param ledger 直近 [recentDayCount] 日分以上の家計簿
     */
    fun calculate(
        answers: List<AnswerRecord>,
        tagsByQuestion: Map<String, List<String>>,
        ledger: List<LedgerEntry>,
        now: Instant,
        recentDayCount: Int = DEFAULT_RECENT_DAYS,
    ): StudyStats {
        val today = economy.logicalDayOf(now)
        val answersByDay = answers.groupBy { economy.logicalDayOf(it.answeredAt) }
        val ledgerByDay = ledger.groupBy { economy.logicalDayOf(it.at) }
        val studiedDays = answersByDay.keys

        val recentDays = (recentDayCount - 1 downTo 0).map { daysAgo ->
            val day = today.minusDays(daysAgo.toLong())
            val dayAnswers = answersByDay[day].orEmpty()
            val dayLedger = ledgerByDay[day].orEmpty()
            DayStats(
                day = day,
                answers = dayAnswers.size,
                correct = dayAnswers.count { it.correct },
                earned = dayLedger.filter { it.type == LedgerEntryType.QUIZ_REWARD }
                    // 借金の返済に回った分（debtChange はマイナス）も「稼いだ時間」に含める
                    .sumOf { it.balanceChange - it.debtChange },
                used = dayLedger.filter { it.type == LedgerEntryType.USAGE && it.note != DEBUG_USAGE_NOTE }
                    .sumOf { -it.balanceChange } +
                    // 監視がオフの間の使用は、借金になった分も使った時間に含める
                    dayLedger.filter { it.type == LedgerEntryType.UNTRACKED_USAGE }
                        .sumOf { it.debtChange - it.balanceChange },
            )
        }

        val tagStats = tagStats(answers, tagsByQuestion)
        return StudyStats(
            totalAnswers = answers.size,
            totalCorrect = answers.count { it.correct },
            currentStreak = currentStreak(studiedDays, today),
            bestStreak = bestStreak(studiedDays),
            studiedToday = today in studiedDays,
            recentDays = recentDays,
            categories = CATEGORY_TAGS.mapNotNull { tag -> tagStats[tag] },
            weakTags = tagStats.values
                .filter { it.tag !in CATEGORY_TAGS && it.tag !in TOPIC_TAGS }
                .filter { it.attempts >= WEAK_MIN_ATTEMPTS && it.accuracy < WEAK_ACCURACY_BELOW }
                .sortedWith(compareBy<TagStats> { it.accuracy }.thenByDescending { it.attempts })
                .take(WEAK_TAG_COUNT),
        )
    }

    /** 今日（まだ解いていなければ昨日）から、さかのぼって何日続いているか */
    private fun currentStreak(studiedDays: Set<LocalDate>, today: LocalDate): Int {
        var day = if (today in studiedDays) today else today.minusDays(1)
        var streak = 0
        while (day in studiedDays) {
            streak++
            day = day.minusDays(1)
        }
        return streak
    }

    private fun bestStreak(studiedDays: Set<LocalDate>): Int {
        var best = 0
        var run = 0
        var previous: LocalDate? = null
        for (day in studiedDays.sorted()) {
            run = if (previous != null && previous.plusDays(1) == day) run + 1 else 1
            best = maxOf(best, run)
            previous = day
        }
        return best
    }

    private fun tagStats(
        answers: List<AnswerRecord>,
        tagsByQuestion: Map<String, List<String>>,
    ): Map<String, TagStats> {
        val attempts = mutableMapOf<String, Int>()
        val correct = mutableMapOf<String, Int>()
        for (answer in answers) {
            for (tag in tagsByQuestion[answer.questionId].orEmpty()) {
                attempts.merge(tag, 1, Int::plus)
                // 苦手を見つけるための集計なので、勘で当たった解答は正解に数えない
                if (answer.known) correct.merge(tag, 1, Int::plus)
            }
        }
        return attempts.mapValues { (tag, count) -> TagStats(tag, count, correct[tag] ?: 0) }
    }

    private inline fun <T> List<T>.sumOf(selector: (T) -> Duration): Duration =
        fold(Duration.ZERO) { sum, item -> sum + selector(item) }

    companion object {
        const val DEFAULT_RECENT_DAYS = 7

        /** 大きな分野。分野ごとの正答率として表示する */
        val CATEGORY_TAGS = listOf("vocabulary", "grammar", "reading")

        /** 話題を表すタグ（苦手分野の対象にしない） */
        val TOPIC_TAGS = setOf("business")

        /** 苦手なところに出すのは、この回数以上解いた分野だけ（1〜2問の結果で決めつけない） */
        const val WEAK_MIN_ATTEMPTS = 3
        const val WEAK_ACCURACY_BELOW = 0.8f
        const val WEAK_TAG_COUNT = 3

        /** デバッグ版の「残高を0にする」ボタンの記録。使った時間に数えない */
        const val DEBUG_USAGE_NOTE = "debug"
    }
}
