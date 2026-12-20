package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.QuestionHistory
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.toJavaDuration

/**
 * 文法・長文・リスニングの間隔反復（忘れかけたころに出し直す）の予定。
 *
 * 正解が続くほど、次に出すまでの間隔を広げ、まちがえたら最初に戻る。
 * 単語カードを箱に分けて、覚えたカードほど見直す回数を減らす「ライトナー方式」と同じ考え方。
 * SM-2（Anki など）は「どのくらい簡単だったか」の5段階の評価を使うが、
 * 文法と長文の答えは正解・不正解の2つだけなので、決まった間隔の段を使う。
 *
 * - 一度もまちがえていない問題（初めから知っていた）は、忘れにくいので間隔を長くする（[knownIntervals]）。
 *   一度でもまちがえた問題は忘れやすいので、短い間隔から広げる（[learnedIntervals]）
 * - 単語とちがい、問題そのもの（文や本文）を覚えてしまうと力がつかない。
 *   そのため、まちがえた問題も、答えを忘れるくらい間をあけてから出し直す。内容が記憶に残りやすい長文は特に長くする
 *
 * @property relearnInterval まちがえた問題を出し直すまでの間隔（この種類でいちばん短い間隔）
 * @property knownIntervals 一度もまちがえていない問題の、続けて正解した回数ごとの間隔（1回目、2回目…）
 * @property learnedIntervals 一度でもまちがえた問題の、続けて正解した回数ごとの間隔
 * @property memorizedInterval 次に出すまでの間隔がこれ以上なら「覚えた」とみなす
 * @property mix 復習と新しい問題を混ぜる割合
 */
enum class ReviewSchedule(
    val relearnInterval: Duration,
    val knownIntervals: List<Duration>,
    val learnedIntervals: List<Duration>,
    val memorizedInterval: Duration,
    val mix: ReviewMix,
) {
    GRAMMAR(
        relearnInterval = 3.days,
        knownIntervals = listOf(14.days, 45.days, 120.days),
        learnedIntervals = listOf(5.days, 12.days, 30.days, 60.days, 120.days),
        memorizedInterval = 30.days,
        mix = ReviewMix(min = 0.25, max = 0.65, fullAt = 30),
    ),
    READING(
        relearnInterval = 14.days,
        knownIntervals = listOf(30.days, 60.days, 120.days),
        learnedIntervals = listOf(30.days, 60.days, 120.days),
        memorizedInterval = 60.days,
        mix = ReviewMix(min = 0.25, max = 0.5, fullAt = 10),
    ),

    /** 短い会話は内容を覚えやすいので、文法より間をあける */
    LISTENING(
        relearnInterval = 5.days,
        knownIntervals = listOf(21.days, 60.days, 120.days),
        learnedIntervals = listOf(10.days, 21.days, 60.days, 120.days),
        memorizedInterval = 60.days,
        mix = ReviewMix(min = 0.25, max = 0.6, fullAt = 20),
    ),
    ;

    /** 次に出すまでの間隔 */
    fun interval(history: QuestionHistory): Duration {
        if (history.correctStreak == 0) return relearnInterval
        val neverMissed = history.correctCount == history.attempts
        val intervals = if (neverMissed) knownIntervals else learnedIntervals
        return intervals[minOf(history.correctStreak, intervals.size) - 1]
    }

    /** 次に出す予定の日時 */
    fun dueAt(history: QuestionHistory): Instant = history.lastAnsweredAt.plus(interval(history).toJavaDuration())

    fun isDue(history: QuestionHistory, now: Instant): Boolean = !dueAt(history).isAfter(now)

    fun isMemorized(history: QuestionHistory): Boolean = interval(history) >= memorizedInterval
}
