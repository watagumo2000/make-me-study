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
 * 優先順位：
 * 1. 前回まちがえた問題（復習）
 * 2. まだ解いていない問題
 * 3. 前回正解した問題（解いたのが古い順）
 * 4. 直近 [cooldown] 以内に解いた問題（同じ問題が続かないよう最後に回す）
 */
class QuestionPicker @Inject constructor() {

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
        val cooldownStart = now.minus(cooldown.toJavaDuration())

        val (recent, notRecent) = questions
            .filter { it.level <= maxLevel }
            .partition { q -> history[q.id]?.lastAnsweredAt?.isAfter(cooldownStart) == true }

        val review = notRecent
            .filter { history[it.id]?.lastCorrect == false }
            .sortedBy { history.getValue(it.id).lastAnsweredAt }
        val unseen = notRecent.filter { it.id !in history }.shuffled(random)
        val mastered = notRecent
            .filter { history[it.id]?.lastCorrect == true }
            .sortedBy { history.getValue(it.id).lastAnsweredAt }
        val recentOldestFirst = recent.sortedBy { history.getValue(it.id).lastAnsweredAt }

        return (review + unseen + mastered + recentOldestFirst).take(count)
    }

    companion object {
        val DEFAULT_COOLDOWN: Duration = 30.minutes
    }
}
