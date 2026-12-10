package com.makemestudy.core.model

import java.time.Instant

/** 問題に答えた記録1件。出題の優先順位や統計に使う */
data class AnswerRecord(val questionId: String, val answeredAt: Instant, val correct: Boolean, val tier: RecoveryTier)

/** 問題ごとに集計した解答履歴 */
data class QuestionHistory(
    val questionId: String,
    val attempts: Int,
    val correctCount: Int,
    val lastAnsweredAt: Instant,
    val lastCorrect: Boolean,
)
