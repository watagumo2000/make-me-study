package com.makemestudy.core.model

import java.time.Instant
import kotlin.time.Duration

/**
 * 問題に答えた記録1件。出題の優先順位や統計に使う。
 *
 * @property score 英訳・和訳の採点（1〜10点）。ほかの問題と、「わからない」を押したときは null
 * @property guessed 正解したが、勘で当たったと申告した
 * @property responseTime 問題が出てから答えるまでの時間。単語の覚え具合に使う。記録を始める前の解答は null
 */
data class AnswerRecord(
    val questionId: String,
    val answeredAt: Instant,
    val correct: Boolean,
    val tier: RecoveryTier,
    val responseTime: Duration? = null,
    val score: Int? = null,
    val guessed: Boolean = false,
) {
    /** わかっていて正解した。勘で当たった問題は、復習の予定・実力・苦手の分析ではまちがいと同じに扱う */
    val known: Boolean get() = correct && !guessed
}

/**
 * 問題ごとに集計した解答履歴。勘で当たった解答（[AnswerRecord.guessed]）は、正解に数えない。
 *
 * @property correctStreak 最後から数えて、続けて正解した回数（最後にまちがえていれば 0）。復習の間隔を決める
 */
data class QuestionHistory(
    val questionId: String,
    val attempts: Int,
    val correctCount: Int,
    val lastAnsweredAt: Instant,
    val lastCorrect: Boolean,
    val correctStreak: Int = if (lastCorrect) 1 else 0,
) {
    companion object {
        /** 解答の記録から、問題ごとの履歴を作る */
        fun fromAnswers(answers: List<AnswerRecord>): Map<String, QuestionHistory> =
            answers.sortedBy { it.answeredAt }.groupBy { it.questionId }.mapValues { (questionId, records) ->
                QuestionHistory(
                    questionId = questionId,
                    attempts = records.size,
                    correctCount = records.count { it.known },
                    lastAnsweredAt = records.last().answeredAt,
                    lastCorrect = records.last().known,
                    correctStreak = records.takeLastWhile { it.known }.size,
                )
            }
    }
}
