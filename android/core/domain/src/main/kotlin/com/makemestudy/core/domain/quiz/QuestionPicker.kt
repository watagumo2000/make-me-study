package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionHistory
import com.makemestudy.core.model.Skill
import java.time.Instant
import javax.inject.Inject
import kotlin.math.ln
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.toJavaDuration

/**
 * 次に出す問題を選ぶ。
 *
 * 単独の問題は1問ずつ、長文は本文ごと（本文1つと、その設問すべて）に、次の優先順位で選ぶ。
 * 1. 前回まちがえた問題（出し直し）。本文なら、設問を1つでもまちがえたもの
 * 2. 復習の予定日が来た問題（[ReviewSchedule]）と、まだ解いていない問題を、半々くらいで混ぜる。
 *    復習は予定日を過ぎているものほど先。まだ解いていない問題は、分野ごとの実力値（[ratings]）に
 *    合うレベルほど先に出やすい（[SkillRating.fit]）
 * 3. 復習の予定日がまだ来ていない問題（予定日が近い順。ほかに出す問題がないとき）
 * 4. 直近 [cooldown] 以内に解いた問題（同じ問題が続かないよう後に回す）
 * 5. 今の実力では難しすぎる問題（ほかに出す問題がないときだけ）
 *
 * [ratings] にない分野は、[SkillRating.INITIAL] とみなす。
 */
class QuestionPicker @Inject constructor() {

    /** 単独の問題（文法・語順並べ替え。単語、長文、英訳・和訳は除く）を [count] 問選ぶ */
    fun pick(
        questions: List<Question>,
        history: Map<String, QuestionHistory>,
        count: Int,
        ratings: Map<Skill, Double>,
        now: Instant,
        random: Random = Random.Default,
        cooldown: Duration = DEFAULT_COOLDOWN,
    ): List<Question> {
        require(count > 0) { "出題数は1以上: $count" }
        val units = questions.filter { it.type.skill == Skill.GRAMMAR }.map { listOf(it) }
        return order(units, history, ratings, now, random, cooldown).take(count).flatten()
    }

    /**
     * 英訳・和訳を [count] 問選ぶ。順番の決め方は文法の問題と同じ（自分でつけた採点で、復習の予定が決まる）。
     * 同じ文の英訳と和訳は、同じ回に出すと答えがわかってしまうので片方だけ
     */
    fun pickTranslations(
        questions: List<Question>,
        history: Map<String, QuestionHistory>,
        count: Int,
        ratings: Map<Skill, Double>,
        now: Instant,
        random: Random = Random.Default,
        cooldown: Duration = DEFAULT_COOLDOWN,
    ): List<Question> {
        require(count > 0) { "出題数は1以上: $count" }
        val units = questions.filter { it.type.isTranslation }.map { listOf(it) }
        return order(units, history, ratings, now, random, cooldown).flatten()
            .distinctBy { QuestionIds.baseIdOf(it.id) }
            .take(count)
    }

    /**
     * 単語を [count] 語選ぶ。単語は暗記向けの予定（[VocabularySchedule]、[memories]）で出す。
     * 1. 予定日が来た単語（まちがえた単語 → 予定日を過ぎているものほど先）
     * 2. まだ出していない単語（実力値に合うレベルほど先に出やすい）
     * 3. 予定日がまだの単語（予定日が近い順。ほかに出す単語がないとき）
     * 4. 今の実力では難しすぎる単語
     */
    fun pickWords(
        questions: List<Question>,
        memories: Map<String, WordMemory>,
        count: Int,
        ratings: Map<Skill, Double>,
        now: Instant,
        random: Random = Random.Default,
    ): List<Question> {
        require(count > 0) { "出題数は1以上: $count" }
        val rating = ratings[Skill.VOCABULARY] ?: SkillRating.INITIAL
        fun fit(question: Question) = SkillRating.fit(rating, question.level)

        val words = questions.filter { it.type.skill == Skill.VOCABULARY }
        val (reachable, tooHard) = words.partition { fit(it) > 0.0 }
        val (seen, unseen) = reachable.partition { it.id in memories }
        val (due, notDue) = seen.partition { memories.getValue(it.id).isDue(now) }

        return (
            due.sortedWith(compareBy({ memories.getValue(it.id).lastCorrect }, { memories.getValue(it.id).dueAt })) +
                unseen.weightedShuffle(random, ::fit) +
                notDue.sortedBy { memories.getValue(it.id).dueAt } +
                tooHard.sortedBy { it.level }
            )
            // 同じ単語の表と裏（英→日 と 日→英）は、同じ回に出すと答えがわかってしまうので片方だけ
            .distinctBy { QuestionIds.baseIdOf(it.id) }
            .take(count)
    }

    /** 長文を本文 [passageCount] 個分選ぶ。設問は本文ごとに、データに書いた順で並ぶ */
    fun pickPassages(
        questions: List<Question>,
        history: Map<String, QuestionHistory>,
        passageCount: Int,
        ratings: Map<Skill, Double>,
        now: Instant,
        random: Random = Random.Default,
        cooldown: Duration = DEFAULT_COOLDOWN,
    ): List<Question> {
        require(passageCount > 0) { "本文の数は1以上: $passageCount" }
        val units = questions.filter { it.passage != null }.groupBy { it.passage?.id }.values.toList()
        return order(units, history, ratings, now, random, cooldown).take(passageCount).flatten()
    }

    /** 問題のまとまり（単独の問題1つ、または本文1つ分の設問）を、出す順に並べる */
    private fun order(
        units: List<List<Question>>,
        history: Map<String, QuestionHistory>,
        ratings: Map<Skill, Double>,
        now: Instant,
        random: Random,
        cooldown: Duration,
    ): List<List<Question>> {
        val cooldownStart = now.minus(cooldown.toJavaDuration())
        fun answered(unit: List<Question>) = unit.mapNotNull { history[it.id] }
        fun lastAnsweredAt(unit: List<Question>) = answered(unit).maxOf { it.lastAnsweredAt }

        // 本文は、設問のうちいちばん早く復習の予定日が来るものに合わせる
        fun dueAt(unit: List<Question>) = answered(unit).minOf(ReviewSchedule::dueAt)

        // まとまりの中の問題は、同じ分野・同じレベル（本文の設問はすべて本文のレベル）
        fun fit(unit: List<Question>): Double {
            val first = unit.first()
            return SkillRating.fit(ratings[first.type.skill] ?: SkillRating.INITIAL, first.level)
        }

        val (reachable, tooHard) = units.partition { fit(it) > 0.0 }
        val (seen, unseen) = reachable.partition { answered(it).isNotEmpty() }
        val (recent, notRecent) = seen.partition { lastAnsweredAt(it).isAfter(cooldownStart) }
        val (relearn, reviewed) = notRecent.partition { unit -> answered(unit).any { !it.lastCorrect } }
        val (due, notDue) = reviewed.partition { !dueAt(it).isAfter(now) }

        return relearn.sortedBy(::lastAnsweredAt) +
            mix(due.sortedBy(::dueAt), unseen.weightedShuffle(random, ::fit), random) +
            notDue.sortedBy(::dueAt) +
            recent.sortedBy(::lastAnsweredAt) +
            tooHard.sortedBy { unit -> unit.first().level }
    }

    /**
     * 復習（[reviews]）と新しい問題（[fresh]）を、[REVIEW_SHARE] の割合で混ぜる。それぞれの中の順は変えない。
     * 復習ばかり、または新しい問題ばかりにならないようにする。
     */
    private fun <T> mix(reviews: List<T>, fresh: List<T>, random: Random): List<T> {
        val result = ArrayList<T>(reviews.size + fresh.size)
        var r = 0
        var f = 0
        while (r < reviews.size && f < fresh.size) {
            if (random.nextDouble() < REVIEW_SHARE) result += reviews[r++] else result += fresh[f++]
        }
        return result + reviews.drop(r) + fresh.drop(f)
    }

    /**
     * 重みつきのシャッフル。重みが大きいものほど前に来やすいが、小さいものも前に来ることがある。
     * 各要素に「乱数 ^ (1 / 重み)」の鍵をつけて大きい順に並べる方法（Efraimidis–Spirakis）。
     * 対数をとって「ln(乱数) / 重み」で比べる（同じ順になり、小さい数の計算誤差に強い）。
     */
    private fun <T> List<T>.weightedShuffle(random: Random, weight: (T) -> Double): List<T> =
        map { it to ln(random.nextDouble().coerceAtLeast(Double.MIN_VALUE)) / weight(it) }
            .sortedByDescending { it.second }
            .map { it.first }

    companion object {
        val DEFAULT_COOLDOWN: Duration = 30.minutes

        /** 復習の予定日が来た問題と新しい問題を混ぜるときの、復習の割合 */
        const val REVIEW_SHARE = 0.5
    }
}
