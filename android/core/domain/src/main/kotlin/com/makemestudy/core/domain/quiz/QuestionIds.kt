package com.makemestudy.core.domain.quiz

/**
 * アプリが作る問題の id の決まり。
 * 元の問題（または単語・文）の id に「~」と向きをつける（例：単語の逆向き "v-001~rev"、英訳 "s1-001~ja-en"）。
 */
object QuestionIds {
    const val SEPARATOR = '~'

    /**
     * 元の id（単語や文そのものの id）。同じ単語・文から作った問題どうしは同じになる。
     * 同じ回に出すと答えがわかってしまうので、片方を出したらもう片方は出さない、という判定に使う
     */
    fun baseIdOf(questionId: String): String = questionId.substringBefore(SEPARATOR)
}
