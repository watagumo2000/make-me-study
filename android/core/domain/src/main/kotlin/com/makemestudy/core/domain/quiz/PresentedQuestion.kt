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

    /** 並べ替えの文の終わりの記号（. ? !）。語句につけると最後の語句がわかってしまうので、分けて表示する */
    val endMark: String get() = if (isWordOrder) question.choices.last().takeLast(1) else ""

    fun isCorrect(choiceIndex: Int): Boolean = choiceIndex == correctIndex

    /**
     * 並べ替えの答え合わせ。[order] は [choices] の位置を、並べた順に持つ。
     * 同じ語が2回出る問題もあるので、位置ではなく語句の並びで比べる。
     * ほかにも正しい並びがあれば（[Question.alternatives]）、それも正解にする。
     */
    fun isCorrectOrder(order: List<Int>): Boolean {
        if (order.size != choices.size) return false
        val sentence = order.joinToString(" ") { choices[it] }
        val accepted = question.alternatives + question.wordOrderTokens().joinToString(" ")
        return accepted.any { it.equals(sentence, ignoreCase = true) }
    }
}

/**
 * 並べ替えで画面に出す語句（正しい順）。最初の語句の大文字と、最後の語句の記号は、
 * どこに置くかのヒントになるので取る。I（I'm、I'd など）は、文のどこでも大文字なのでそのまま。
 */
fun Question.wordOrderTokens(): List<String> = choices.mapIndexed { i, token ->
    val word = if (i == choices.lastIndex) token.dropLast(1) else token
    if (i == 0 && !ALWAYS_CAPITAL.matches(word)) word.replaceFirstChar { it.lowercase() } else word
}

fun Question.present(random: Random = Random.Default): PresentedQuestion {
    if (type == QuestionType.WORD_ORDER) {
        // 最初から正しい順に並んでいると問題にならないので、並びが変わるまでシャッフルし直す
        val tokens = wordOrderTokens()
        var shuffled = tokens.shuffled(random)
        repeat(MAX_RESHUFFLE) { if (shuffled == tokens) shuffled = tokens.shuffled(random) }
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
private val ALWAYS_CAPITAL = Regex("I('.+)?")
