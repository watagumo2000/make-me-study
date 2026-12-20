package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionHistory
import com.makemestudy.core.model.Skill
import java.time.Instant
import javax.inject.Inject
import kotlin.math.ln
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.toJavaDuration

/**
 * 次に出す問題を選ぶ。
 *
 * 単独の問題は1問ずつ、長文は本文ごと（本文1つと、その設問すべて）に、次の優先順位で選ぶ。
 * 1. 復習の予定日が来た問題と、まだ解いていない問題を、種類ごとの割合で混ぜる（[ReviewMix]。復習待ちが多いほど復習を増やす）
 *    - 復習は、決めた間隔のわりに長くあいたものほど先。間隔の短い、まちがえたばかりの問題が先になりやすい
 *    - まだ解いていない問題は、分野ごとの実力値（ratings）に合うレベルほど先に出やすい（[SkillRating.fit]）
 * 2. 予定日がまだ来ていない問題（ほかに出す問題がないとき）。覚えてしまわないよう、最後に見たのが古い順
 * 3. 今の実力では難しすぎる問題（ほかに出す問題がないときだけ）
 *
 * まちがえた問題も、予定日が来るまでは 2 に入る。予定日が来ても新しい問題と混ぜるので、復習ばかりにはならない。
 * 同じ単語・文から作った別の問題（英→日 と 日→英、英訳と和訳、並べ替えとその英訳）を最近見た問題も、
 * 答えがわかってしまうので 2 に回す。
 *
 * ratings にない分野は、[SkillRating.INITIAL] とみなす。
 */
class QuestionPicker @Inject constructor() {

    /** 単独の問題（文法・語順並べ替え。単語、長文、リスニング、英訳・和訳は除く）を [count] 問選ぶ */
    fun pick(
        questions: List<Question>,
        history: Map<String, QuestionHistory>,
        count: Int,
        ratings: Map<Skill, Double>,
        now: Instant,
        random: Random = Random.Default,
    ): List<Question> =
        pickSingles(Skill.GRAMMAR, ReviewSchedule.GRAMMAR, questions, history, count, ratings, now, random)

    /** リスニング（応答問題）を [count] 問選ぶ */
    fun pickListening(
        questions: List<Question>,
        history: Map<String, QuestionHistory>,
        count: Int,
        ratings: Map<Skill, Double>,
        now: Instant,
        random: Random = Random.Default,
    ): List<Question> =
        pickSingles(Skill.LISTENING, ReviewSchedule.LISTENING, questions, history, count, ratings, now, random)

    private fun pickSingles(
        skill: Skill,
        schedule: ReviewSchedule,
        questions: List<Question>,
        history: Map<String, QuestionHistory>,
        count: Int,
        ratings: Map<Skill, Double>,
        now: Instant,
        random: Random,
    ): List<Question> {
        require(count > 0) { "出題数は1以上: $count" }
        val units = questions.filter { it.type.skill == skill }.map { listOf(it) }
        return orderUnits(units, history, schedule, ratings, now, random).take(count).flatten()
    }

    /** 長文を本文 [passageCount] 個分選ぶ。設問は本文ごとに、データに書いた順で並ぶ */
    fun pickPassages(
        questions: List<Question>,
        history: Map<String, QuestionHistory>,
        passageCount: Int,
        ratings: Map<Skill, Double>,
        now: Instant,
        random: Random = Random.Default,
    ): List<Question> {
        require(passageCount > 0) { "本文の数は1以上: $passageCount" }
        val units = questions.filter { it.passage != null }.groupBy { it.passage?.id }.values.toList()
        return orderUnits(units, history, ReviewSchedule.READING, ratings, now, random).take(passageCount).flatten()
    }

    /**
     * 単語を [count] 語選ぶ。復習の予定は暗記向けのもの（[VocabularySchedule]、[memories]）を使う。
     * [history] は、同じ単語の逆向きの問題などを最近見たかどうかを調べるのに使う
     */
    fun pickWords(
        questions: List<Question>,
        memories: Map<String, WordMemory>,
        history: Map<String, QuestionHistory>,
        count: Int,
        ratings: Map<Skill, Double>,
        now: Instant,
        random: Random = Random.Default,
    ): List<Question> =
        pickByMemory(Skill.VOCABULARY, MemoryPlan.WORDS, questions, memories, history, count, ratings, now, random)

    /** 英訳・和訳を [count] 文選ぶ。順番の決め方は単語と同じ（[memories] は10点満点の採点から作る） */
    fun pickTranslations(
        questions: List<Question>,
        memories: Map<String, WordMemory>,
        history: Map<String, QuestionHistory>,
        count: Int,
        ratings: Map<Skill, Double>,
        now: Instant,
        random: Random = Random.Default,
    ): List<Question> {
        val plan = MemoryPlan.TRANSLATION
        return pickByMemory(Skill.TRANSLATION, plan, questions, memories, history, count, ratings, now, random)
    }

    private fun pickByMemory(
        skill: Skill,
        plan: MemoryPlan,
        questions: List<Question>,
        memories: Map<String, WordMemory>,
        history: Map<String, QuestionHistory>,
        count: Int,
        ratings: Map<Skill, Double>,
        now: Instant,
        random: Random,
    ): List<Question> {
        require(count > 0) { "出題数は1以上: $count" }
        val items = questions.filter { it.type.skill == skill }.map { question ->
            val memory = memories[question.id]
            Candidate(listOf(question), memory?.let { urgency(it.lastAnsweredAt, it.interval, now) })
        }
        return order(items, history, plan.relearnInterval, plan.mix, ratings, now, random)
            .flatten()
            // 同じ単語の表と裏（英→日 と 日→英）、同じ文の英訳と和訳は、同じ回に出すと答えがわかってしまうので片方だけ
            .distinctBy { QuestionIds.baseIdOf(it.id) }
            .take(count)
    }

    /** 問題のまとまり（単独の問題1つ、または本文1つ分の設問）を、出す順に並べる */
    private fun orderUnits(
        units: List<List<Question>>,
        history: Map<String, QuestionHistory>,
        schedule: ReviewSchedule,
        ratings: Map<Skill, Double>,
        now: Instant,
        random: Random,
    ): List<List<Question>> {
        val candidates = units.map { unit ->
            // 本文は、設問のうちいちばん急ぐものに合わせる
            val urgency = unit.mapNotNull { history[it.id] }
                .maxOfOrNull { urgency(it.lastAnsweredAt, schedule.interval(it), now) }
            Candidate(unit, urgency)
        }
        return order(candidates, history, schedule.relearnInterval, schedule.mix, ratings, now, random)
    }

    /** 復習の急ぎ具合：前の解答からたった時間が、決めた間隔の何倍か。1 以上なら予定日が来ている */
    private fun urgency(lastAnsweredAt: Instant, interval: Duration, now: Instant): Double =
        java.time.Duration.between(lastAnsweredAt, now).toMillis().toDouble() / interval.inWholeMilliseconds

    /** 出す候補（単独の問題1つ、または本文1つ分の設問）。[urgency] が null ならまだ解いていない */
    private data class Candidate(val unit: List<Question>, val urgency: Double?) {
        /** まとまりの中の問題は、同じ分野・同じレベル（本文の設問はすべて本文のレベル）なので、代表の1問で見る */
        val question: Question get() = unit.first()
    }

    /** 候補を出す順に並べる。[siblingGap] は、同じ単語・文の別の問題を見てからあける間隔 */
    private fun order(
        candidates: List<Candidate>,
        history: Map<String, QuestionHistory>,
        siblingGap: Duration,
        mix: ReviewMix,
        ratings: Map<Skill, Double>,
        now: Instant,
        random: Random,
    ): List<List<Question>> {
        val lastSeen = history.values.groupBy { QuestionIds.baseIdOf(it.questionId) }
            .mapValues { (_, records) -> records.maxOf { it.lastAnsweredAt } }
        fun lastSeenAt(candidate: Candidate): Instant =
            lastSeen[QuestionIds.baseIdOf(candidate.question.id)] ?: Instant.MIN
        fun fit(candidate: Candidate): Double {
            val question = candidate.question
            return SkillRating.fit(ratings[question.type.skill] ?: SkillRating.INITIAL, question.level)
        }

        val gapStart = now.minus(siblingGap.toJavaDuration())
        val (reachable, tooHard) = candidates.partition { fit(it) > 0.0 }
        val (ready, later) = reachable.partition {
            (it.urgency == null || it.urgency >= 1.0) && !lastSeenAt(it).isAfter(gapStart)
        }
        val reviews = ready.filter { it.urgency != null }.sortedByDescending { it.urgency }
        val fresh = ready.filter { it.urgency == null }.weightedShuffle(random, ::fit)

        return (
            mix(reviews, fresh, mix.share(reviews.size), random) +
                later.sortedBy(::lastSeenAt) +
                tooHard.sortedWith(compareBy({ it.question.level }, ::lastSeenAt))
            ).map { it.unit }
    }

    /**
     * 復習（[reviews]）と新しい問題（[fresh]）を、復習の割合 [share] で混ぜる。それぞれの中の順は変えない。
     * 復習ばかり、または新しい問題ばかりにならないようにする。
     */
    private fun <T> mix(reviews: List<T>, fresh: List<T>, share: Double, random: Random): List<T> {
        val result = ArrayList<T>(reviews.size + fresh.size)
        var r = 0
        var f = 0
        while (r < reviews.size && f < fresh.size) {
            if (random.nextDouble() < share) result += reviews[r++] else result += fresh[f++]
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
}
