package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.AnswerRecord
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.Skill
import com.makemestudy.core.model.SkillLevel
import javax.inject.Inject
import kotlin.math.exp

/**
 * 実力値のルール。チェスなどのレーティング（Elo）と同じ考え方で、
 * 「この実力なら、このレベルの問題に何%くらい正解しそうか」を予想し、予想より良ければ上げ、悪ければ下げる。
 *
 * - 実力値と同じレベルの問題には、約73%正解すると予想する。レベルが1つ上なら約27%、1つ下なら約95%
 * - 予想どおりの正答率が続くと実力値は動かない。同じレベルで73%より多く正解し続けると、少しずつ上がる
 * - 予想外の結果ほど大きく動く（簡単な問題をまちがえると大きく下がり、難しい問題に正解すると大きく上がる）
 * - 解き始めの [WARMUP_ANSWERS] 問は動き方を大きくして、本当の実力に早く近づける
 */
object SkillRating {
    /** 何も解いていないときの実力値。中3レベル（L1）から始めて、L2 の問題がたまに出る */
    const val INITIAL = 1.2
    const val MIN = 0.5
    const val MAX = 4.99

    /** 出題でねらう正答率。少し背伸びすれば解ける問題を中心にする */
    const val TARGET_EXPECTED = 0.75

    /** これより正解しそうにない問題は出さない（ほかに出す問題がないときだけ出す） */
    const val MIN_EXPECTED = 0.3

    const val WARMUP_ANSWERS = 20
    private const val WARMUP_STEP = 0.25
    private const val STEP = 0.12
    private const val SLOPE = 2.0

    /**
     * 前に解いた問題を解き直したときの、動き方の割合。問題を覚えていて正解することがあるので、
     * そのまま数えると実力が高く出すぎ、難しい問題が早く出てしまう。
     */
    const val REPEAT_WEIGHT = 0.25
    private const val SAME_LEVEL_BIAS = 1.0

    /** 実力値 [rating] の人が、レベル [level] の問題に正解する確率の予想 */
    fun expectedCorrect(rating: Double, level: Int): Double =
        1.0 / (1.0 + exp(-(SLOPE * (rating - level) + SAME_LEVEL_BIAS)))

    /** 1問答えたあとの実力値。[answers] はこの問題より前にこの分野で答えた数、[repeated] は前に解いたことがある問題か */
    fun updated(rating: Double, answers: Int, level: Int, correct: Boolean, repeated: Boolean = false): Double {
        val step = (if (answers < WARMUP_ANSWERS) WARMUP_STEP else STEP) * if (repeated) REPEAT_WEIGHT else 1.0
        val actual = if (correct) 1.0 else 0.0
        return (rating + step * (actual - expectedCorrect(rating, level))).coerceIn(MIN, MAX)
    }

    /**
     * 出題のときの、レベル [level] の問題の選ばれやすさ（0.0〜1.0）。0.0 は難しすぎて出さない。
     * 予想の正答率が [TARGET_EXPECTED] に近いほど大きい。簡単すぎる問題は、難しい問題より早く出なくなる
     * （同じ問題を解けるのに何度も解いても、力がつかないため）。
     */
    fun fit(rating: Double, level: Int): Double {
        val expected = expectedCorrect(rating, level)
        if (expected < MIN_EXPECTED) return 0.0
        val width = if (expected > TARGET_EXPECTED) EASY_WIDTH else HARD_WIDTH
        val distance = (expected - TARGET_EXPECTED) / width
        return maxOf(exp(-distance * distance), MIN_FIT)
    }

    /** 今の実力で出してよいレベルか */
    fun isWithinReach(rating: Double, level: Int): Boolean = fit(rating, level) > 0.0

    private const val EASY_WIDTH = 0.12
    private const val HARD_WIDTH = 0.25

    /** 出してよい問題の、選ばれやすさの最小値。簡単すぎる問題も、ほかがなくなれば出せるようにする */
    private const val MIN_FIT = 0.01
}

/** 解答の記録から、分野ごとの実力値を計算する */
class SkillLevelCalculator @Inject constructor() {

    /**
     * [answers] を古い順に1問ずつたどって実力値を更新する。
     * 問題データにない問題（パックの入れ替えで消えた問題など）の解答は飛ばす。
     * 解答の記録だけから毎回計算し直すので、ルールを変えても過去の記録にさかのぼって反映される。
     */
    fun calculate(answers: List<AnswerRecord>, questions: Map<String, Question>): Map<Skill, SkillLevel> {
        val levels = Skill.entries.associateWith { SkillLevel(it, SkillRating.INITIAL, answers = 0) }.toMutableMap()
        val seen = mutableSetOf<String>()
        answers.sortedBy { it.answeredAt }.forEach { answer ->
            val question = questions[answer.questionId] ?: return@forEach
            val skill = question.type.skill
            val current = levels.getValue(skill)
            levels[skill] = current.copy(
                rating = SkillRating.updated(
                    rating = current.rating,
                    answers = current.answers,
                    level = question.level,
                    correct = answer.known,
                    repeated = !seen.add(answer.questionId),
                ),
                answers = current.answers + 1,
            )
        }
        return levels
    }
}
