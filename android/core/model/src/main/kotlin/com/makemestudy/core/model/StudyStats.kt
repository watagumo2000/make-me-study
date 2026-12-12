package com.makemestudy.core.model

import java.time.LocalDate
import kotlin.time.Duration

/**
 * 学習の統計。日付はすべて午前4時区切りの「論理上の日付」。
 *
 * @property currentStreak 今の連続日数。今日まだ解いていなくても、昨日まで続いていれば切れていない
 * @property recentDays 直近の日ごとの記録（古い順。最後が今日）
 * @property categories 大きな分野（単語、文法、読解）ごとの正答率
 * @property weakTags 苦手なところ（細かい分野のうち、正答率が低いもの。低い順）
 * @property skillLevels 分野ごとの実力（[Skill] の順）。出題の難しさはこれに合わせて変わる
 * @property review 文法・長文・英訳和訳の、間隔反復（復習）の状況
 * @property vocabulary 単語の暗記の状況（単語は別の予定で出す）
 */
data class StudyStats(
    val totalAnswers: Int,
    val totalCorrect: Int,
    val currentStreak: Int,
    val bestStreak: Int,
    val studiedToday: Boolean,
    val recentDays: List<DayStats>,
    val categories: List<TagStats>,
    val weakTags: List<TagStats>,
    val skillLevels: List<SkillLevel> = emptyList(),
    val review: ReviewStats = ReviewStats(),
    val vocabulary: ReviewStats = ReviewStats(),
) {
    /** 正答率（0.0〜1.0）。まだ1問も解いていなければ null */
    val accuracy: Float? get() = if (totalAnswers == 0) null else totalCorrect.toFloat() / totalAnswers

    /** 直近の日々で、問題で稼いだ時間の合計 */
    val recentEarned: Duration get() = recentDays.fold(Duration.ZERO) { sum, day -> sum + day.earned }

    /** 直近の日々で、アプリに使った時間の合計 */
    val recentUsed: Duration get() = recentDays.fold(Duration.ZERO) { sum, day -> sum + day.used }
}

/**
 * 1日分の記録。
 *
 * @property earned 問題で稼いだ時間（借金の返済に回った分も含む）
 * @property used アプリに使った時間
 */
data class DayStats(val day: LocalDate, val answers: Int, val correct: Int, val earned: Duration, val used: Duration)

/** 分野ごとの成績。[tag] は問題データの tags の値（"vocabulary"、"preposition" など） */
data class TagStats(val tag: String, val attempts: Int, val correct: Int) {
    val accuracy: Float get() = if (attempts == 0) 0f else correct.toFloat() / attempts
}

/**
 * 間隔反復（復習）の状況。数はすべて問題の数（長文は設問の数）。
 *
 * @property due 復習の予定日が来ている問題（まちがえて出し直しを待っている問題を含む）
 * @property learning 解いたことがあり、まだ覚えていない問題
 * @property memorized 覚えた問題（文法・長文は続けて4回正解、単語・英訳和訳は次に出るのが3週間以上先）
 * @property total 出せる問題の数
 */
data class ReviewStats(val due: Int = 0, val learning: Int = 0, val memorized: Int = 0, val total: Int = 0) {
    val unseen: Int get() = (total - learning - memorized).coerceAtLeast(0)

    operator fun plus(other: ReviewStats) = ReviewStats(
        due = due + other.due,
        learning = learning + other.learning,
        memorized = memorized + other.memorized,
        total = total + other.total,
    )
}
