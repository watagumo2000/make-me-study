package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionHistory
import java.time.Instant
import javax.inject.Inject
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.toJavaDuration

/**
 * 次に出す問題を選ぶ。フェーズ1の簡易版で、フェーズ3で間隔反復（忘れかけた頃に出す）に置き換える。
 *
 * 単独の問題は1問ずつ、読解問題は本文ごと（本文1つと、その設問すべて）に、次の優先順位で選ぶ。
 * 1. 前回まちがえた問題（復習）。本文なら、設問を1つでもまちがえたもの
 * 2. まだ解いていない問題
 * 3. 前回正解した問題（解いたのが古い順）
 * 4. 直近 [cooldown] 以内に解いた問題（同じ問題が続かないよう最後に回す）
 */
class QuestionPicker @Inject constructor() {

    /** 単独の問題（読解以外）を [count] 問選ぶ */
    fun pick(
        questions: List<Question>,
        history: Map<String, QuestionHistory>,
        count: Int,
        maxLevel: Int,
        now: Instant,
        random: Random = Random.Default,
        cooldown: Duration = DEFAULT_COOLDOWN,
    ): List<Question> {
        require(count > 0) { "出題数は1以上: $count" }
        val units = questions.filter { it.passage == null && it.level <= maxLevel }.map { listOf(it) }
        return order(units, history, now, random, cooldown).take(count).flatten()
    }

    /** 読解問題を本文 [passageCount] 個分選ぶ。設問は本文ごとに、データに書いた順で並ぶ */
    fun pickPassages(
        questions: List<Question>,
        history: Map<String, QuestionHistory>,
        passageCount: Int,
        maxLevel: Int,
        now: Instant,
        random: Random = Random.Default,
        cooldown: Duration = DEFAULT_COOLDOWN,
    ): List<Question> {
        require(passageCount > 0) { "本文の数は1以上: $passageCount" }
        val units = questions
            .filter { q -> q.passage.let { it != null && it.level <= maxLevel } }
            .groupBy { it.passage?.id }
            .values
            .toList()
        return order(units, history, now, random, cooldown).take(passageCount).flatten()
    }

    /** 問題のまとまり（単独の問題1つ、または本文1つ分の設問）を、出す順に並べる */
    private fun order(
        units: List<List<Question>>,
        history: Map<String, QuestionHistory>,
        now: Instant,
        random: Random,
        cooldown: Duration,
    ): List<List<Question>> {
        val cooldownStart = now.minus(cooldown.toJavaDuration())
        fun answered(unit: List<Question>) = unit.mapNotNull { history[it.id] }
        fun lastAnsweredAt(unit: List<Question>) = answered(unit).maxOf { it.lastAnsweredAt }

        val (seen, unseen) = units.partition { answered(it).isNotEmpty() }
        val (recent, notRecent) = seen.partition { lastAnsweredAt(it).isAfter(cooldownStart) }
        val (review, mastered) = notRecent.partition { unit -> answered(unit).any { !it.lastCorrect } }

        return review.sortedBy(::lastAnsweredAt) +
            unseen.shuffled(random) +
            mastered.sortedBy(::lastAnsweredAt) +
            recent.sortedBy(::lastAnsweredAt)
    }

    companion object {
        val DEFAULT_COOLDOWN: Duration = 30.minutes
    }
}
