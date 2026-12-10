package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
import kotlin.random.Random

/**
 * 画面に出す形の問題。選択肢（並べ替えなら語句）をシャッフルし、シャッフル後の正解の位置を持つ。
 * 毎回並びが変わるので、「正解はいつも2番目」のような覚え方ができない。
 *
 * @property correctIndex 4択の正解の位置。並べ替えでは使わない（-1）
 */
data class PresentedQuestion(val question: Question, val choices: List<String>, val correctIndex: Int) {
    val isWordOrder: Boolean get() = question.type == QuestionType.WORD_ORDER

    fun isCorrect(choiceIndex: Int): Boolean = choiceIndex == correctIndex

    /**
     * 並べ替えの答え合わせ。[order] は [choices] の位置を、並べた順に持つ。
     * 同じ語が2回出る問題もあるので、位置ではなく語句の並びで比べる。
     */
    fun isCorrectOrder(order: List<Int>): Boolean =
        order.size == choices.size && order.map { choices[it] } == question.choices
}

fun Question.present(random: Random = Random.Default): PresentedQuestion {
    if (type == QuestionType.WORD_ORDER) {
        // 最初から正しい順に並んでいると問題にならないので、並びが変わるまでシャッフルし直す
        var shuffled = choices.shuffled(random)
        repeat(MAX_RESHUFFLE) { if (shuffled == choices) shuffled = choices.shuffled(random) }
        return PresentedQuestion(question = this, choices = shuffled, correctIndex = -1)
    }
    val shuffled = choices.shuffled(random)
    return PresentedQuestion(
        question = this,
        choices = shuffled,
        correctIndex = shuffled.indexOf(answer),
    )
}

private const val MAX_RESHUFFLE = 10
