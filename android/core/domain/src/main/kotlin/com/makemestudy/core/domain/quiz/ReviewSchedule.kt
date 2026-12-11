package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.QuestionHistory
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.toJavaDuration

/**
 * 間隔反復（忘れかけたころに出し直す）の予定。
 *
 * 正解が続くほど、次に出すまでの間隔を広げる（1日 → 3日 → 7日 → 14日 → 30日 → 60日）。
 * まちがえたら最初に戻り、少し時間をおいて（[RELEARN_INTERVAL]）すぐ出し直す。
 *
 * 単語カードを箱に分けて、覚えたカードほど見直す回数を減らす「ライトナー方式」と同じ考え方。
 * SM-2（Anki など）は「どのくらい簡単だったか」の5段階の評価を使うが、
 * このアプリの答えは正解・不正解の2つだけなので、決まった間隔の段を使う。
 */
object ReviewSchedule {
    /** まちがえた問題を出し直すまでの間隔 */
    val RELEARN_INTERVAL: Duration = 30.minutes

    /** 続けて正解した回数ごとの、次に出すまでの間隔（1回なら1日、2回なら3日…） */
    val INTERVALS: List<Duration> = listOf(1.days, 3.days, 7.days, 14.days, 30.days, 60.days)

    /** 続けてこの回数正解したら「覚えた」とみなす（次に出すのが2週間以上先） */
    const val MEMORIZED_STREAK = 4

    fun interval(correctStreak: Int): Duration =
        if (correctStreak == 0) RELEARN_INTERVAL else INTERVALS[minOf(correctStreak, INTERVALS.size) - 1]

    /** 次に出す予定の日時 */
    fun dueAt(history: QuestionHistory): Instant =
        history.lastAnsweredAt.plus(interval(history.correctStreak).toJavaDuration())

    fun isDue(history: QuestionHistory, now: Instant): Boolean = !dueAt(history).isAfter(now)

    fun isMemorized(history: QuestionHistory): Boolean = history.correctStreak >= MEMORIZED_STREAK
}
