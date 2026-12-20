package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.QuestionHistory
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.toJavaDuration

/**
 * 文法と長文の間隔反復（忘れかけたころに出し直す）の予定。
 *
 * 正解が続くほど、次に出すまでの間隔を広げ、まちがえたら最初に戻る。
 * 単語カードを箱に分けて、覚えたカードほど見直す回数を減らす「ライトナー方式」と同じ考え方。
 * SM-2（Anki など）は「どのくらい簡単だったか」の5段階の評価を使うが、
 * 文法と長文の答えは正解・不正解の2つだけなので、決まった間隔の段を使う。
 *
 * 単語とちがい、問題そのもの（文や本文）を覚えてしまうと力がつかない。
 * そのため、まちがえた問題も、答えを忘れるくらい間をあけてから出し直す。内容が記憶に残りやすい長文は特に長くする。
 *
 * @property relearnInterval まちがえた問題を出し直すまでの間隔（この種類でいちばん短い間隔）
 * @property intervals 続けて正解した回数ごとの、次に出すまでの間隔（1回目、2回目…）
 * @property memorizedStreak 続けてこの回数正解したら「覚えた」とみなす
 * @property reviewShare 復習と新しい問題を混ぜるときの、復習の割合
 */
enum class ReviewSchedule(
    val relearnInterval: Duration,
    val intervals: List<Duration>,
    val memorizedStreak: Int,
    val reviewShare: Double,
) {
    GRAMMAR(
        relearnInterval = 3.days,
        intervals = listOf(7.days, 14.days, 30.days, 60.days, 120.days),
        memorizedStreak = 3,
        reviewShare = 0.35,
    ),
    READING(
        relearnInterval = 14.days,
        intervals = listOf(30.days, 60.days, 120.days),
        memorizedStreak = 2,
        reviewShare = 0.25,
    ),
    ;

    fun interval(correctStreak: Int): Duration =
        if (correctStreak == 0) relearnInterval else intervals[minOf(correctStreak, intervals.size) - 1]

    /** 次に出す予定の日時 */
    fun dueAt(history: QuestionHistory): Instant =
        history.lastAnsweredAt.plus(interval(history.correctStreak).toJavaDuration())

    fun isDue(history: QuestionHistory, now: Instant): Boolean = !dueAt(history).isAfter(now)

    fun isMemorized(history: QuestionHistory): Boolean = history.correctStreak >= memorizedStreak
}
