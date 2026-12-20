package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.AnswerRecord
import java.time.Instant
import kotlin.math.roundToLong
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

/**
 * 単語1つ（または英訳・和訳の文1つ）の覚え具合。
 *
 * @property repetitions 続けて正しく思い出せた回数（まちがえると 0 に戻る）
 * @property easiness 覚えやすさ（SM-2 の EF）。速く正解するほど上がり、間隔が早く広がる
 * @property interval 次に出すまでの間隔
 * @property neverMissed 一度もまちがえていない（初めから知っていた）
 */
data class WordMemory(
    val questionId: String,
    val repetitions: Int,
    val easiness: Double,
    val interval: Duration,
    val lastAnsweredAt: Instant,
    val lastCorrect: Boolean,
    val neverMissed: Boolean = false,
) {
    val dueAt: Instant get() = lastAnsweredAt.plus(interval.toJavaDuration())

    fun isDue(now: Instant): Boolean = !dueAt.isAfter(now)

    val isMemorized: Boolean get() = interval >= VocabularySchedule.MEMORIZED_INTERVAL
}

/**
 * 単語と英訳・和訳の、間隔の決め方のちがい。
 * 文は模範訳をそのまま覚えてしまいやすいので、単語より長く間をあける。
 *
 * @property relearnInterval まちがえたときに、もう一度出すまでの間隔（この種類でいちばん短い間隔）
 * @property firstInterval まちがえたあと、1回目の正解のあとの間隔
 * @property secondInterval まちがえたあと、2回続けて正解したあとの間隔
 * @property knownInterval 初めて見て正解したあとの間隔。初めから知っていたので、まちがえたものより忘れにくい
 * @property easyInterval 初めて見て、迷わず（質 5 で）正解したあとの間隔
 * @property mix 復習と新しい問題を混ぜる割合
 */
enum class MemoryPlan(
    val relearnInterval: Duration,
    val firstInterval: Duration,
    val secondInterval: Duration,
    val knownInterval: Duration,
    val easyInterval: Duration,
    val mix: ReviewMix,
) {
    WORDS(
        relearnInterval = 1.days,
        firstInterval = 3.days,
        secondInterval = 7.days,
        knownInterval = 7.days,
        easyInterval = 14.days,
        mix = ReviewMix(min = 0.3, max = 0.85, fullAt = 60),
    ),
    TRANSLATION(
        relearnInterval = 3.days,
        firstInterval = 7.days,
        secondInterval = 14.days,
        knownInterval = 7.days,
        easyInterval = 14.days,
        mix = ReviewMix(min = 0.3, max = 0.7, fullAt = 20),
    ),
}

/**
 * 単語と英訳・和訳の出題の予定。暗記アプリ（Anki など）と同じ SM-2 という方式。
 *
 * 文法や長文（[ReviewSchedule]）は「続けて何回正解したか」だけで決まった間隔を使うが、
 * 単語は覚えたかどうかがはっきり分かれるので、単語ごとに間隔の広がり方を変える。
 *
 * - 答えの質（0〜5）を、正解かどうかと答えるまでの速さで決める（[quality]）。
 *   すぐ答えられた単語は「しっかり覚えている」とみなし、間隔が早く広がる。
 *   英訳・和訳は速さではなく、10点満点の採点で決める（[TranslationScore]）
 * - 正解：初めのうちは決まった間隔（[MemoryPlan]）、それ以降は前の解答からたった時間 × 覚えやすさ（初めは 2.5 倍）。
 *   予定より早く出したときに正解しても、長く覚えていられた証拠にはならないので、間隔は広げない
 * - まちがい・「わからない」・勘で当たった：最初に戻る。答えが記憶に残っているうちに出すと、
 *   思い出す練習にならないので、単語でも1日はあける
 * - 間隔が3週間以上になったら「覚えた」
 */
object VocabularySchedule {
    const val INITIAL_EASINESS = 2.5
    const val MIN_EASINESS = 1.3

    val MEMORIZED_INTERVAL: Duration = 21.days

    /** これより速く正解したら、迷わず思い出せた（質 5） */
    val FAST_ANSWER: Duration = 4.seconds

    /** これより時間がかかった正解は、思い出すのに苦労した（質 3） */
    val SLOW_ANSWER: Duration = 8.seconds

    /**
     * 答えの質。SM-2 の 0〜5 の評価に合わせる。
     * - 5：すぐ正解 / 4：ふつうに正解 / 3：時間がかかって正解 / 2：まちがい・わからない
     * - 答える時間を記録する前の正解は 4 とみなす
     */
    fun quality(correct: Boolean, responseTime: Duration?): Int = when {
        !correct -> 2
        responseTime == null -> 4
        responseTime <= FAST_ANSWER -> 5
        responseTime <= SLOW_ANSWER -> 4
        else -> 3
    }

    /** 1回答えたあとの覚え具合。[memory] は答える前（初めてなら null） */
    fun next(memory: WordMemory?, answer: AnswerRecord, plan: MemoryPlan): WordMemory {
        val quality = answer.score?.let { TranslationScore.bandOf(it).quality }
            ?: quality(answer.known, answer.responseTime)
        val miss = 5 - quality
        val easiness = ((memory?.easiness ?: INITIAL_EASINESS) + 0.1 - miss * (0.08 + miss * 0.02))
            .coerceAtLeast(MIN_EASINESS)
        val repetitions = if (quality < 3) 0 else (memory?.repetitions ?: 0) + 1
        val neverMissed = repetitions > 0 && memory?.neverMissed != false
        val interval = when {
            repetitions == 0 -> plan.relearnInterval
            memory == null -> if (quality == 5) plan.easyInterval else plan.knownInterval
            !neverMissed && repetitions == 1 -> plan.firstInterval
            !neverMissed && repetitions == 2 -> plan.secondInterval
            else -> {
                val elapsed = java.time.Duration.between(memory.lastAnsweredAt, answer.answeredAt).seconds
                maxOf(memory.interval, (elapsed * easiness).roundToLong().seconds)
            }
        }
        return WordMemory(
            questionId = answer.questionId,
            repetitions = repetitions,
            easiness = easiness,
            interval = interval,
            lastAnsweredAt = answer.answeredAt,
            lastCorrect = answer.known,
            neverMissed = neverMissed,
        )
    }

    /** 解答の記録（[questionIds] の問題の分だけ）を古い順にたどって、問題ごとの覚え具合を作る */
    fun memories(answers: List<AnswerRecord>, questionIds: Set<String>, plan: MemoryPlan): Map<String, WordMemory> {
        val memories = mutableMapOf<String, WordMemory>()
        answers.filter { it.questionId in questionIds }.sortedBy { it.answeredAt }.forEach { answer ->
            memories[answer.questionId] = next(memories[answer.questionId], answer, plan)
        }
        return memories
    }
}
