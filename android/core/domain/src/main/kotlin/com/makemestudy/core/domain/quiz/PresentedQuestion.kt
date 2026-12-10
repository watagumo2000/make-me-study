package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.Question
import kotlin.random.Random

/**
 * 画面に出す形の問題。選択肢をシャッフルし、シャッフル後の正解の位置を持つ。
 * 毎回並びが変わるので、「正解はいつも2番目」のような覚え方ができない。
 */
data class PresentedQuestion(val question: Question, val choices: List<String>, val correctIndex: Int) {
    fun isCorrect(choiceIndex: Int): Boolean = choiceIndex == correctIndex
}

fun Question.present(random: Random = Random.Default): PresentedQuestion {
    val shuffled = choices.shuffled(random)
    return PresentedQuestion(
        question = this,
        choices = shuffled,
        correctIndex = shuffled.indexOf(answer),
    )
}
