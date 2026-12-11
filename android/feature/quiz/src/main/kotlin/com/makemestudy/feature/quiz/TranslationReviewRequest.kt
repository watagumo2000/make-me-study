package com.makemestudy.feature.quiz

import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType

/**
 * 英訳・和訳の答えを Claude（ほかのアプリ）に採点してもらうための文。共有メニューで送る。
 * 模範訳と言い回しがちがっても正しい訳は多いので、判定と直し方を聞く。
 */
object TranslationReviewRequest {
    fun build(question: Question, written: String): String {
        val toEnglish = question.type == QuestionType.TRANSLATION_JA_EN
        val kind = if (toEnglish) "和文英訳" else "英文和訳"
        val direction = if (toEnglish) "日本語を英語" else "英語を日本語"
        return """
            |英語の${kind}の答えを採点してください。TOEIC 700点を目指して勉強しています。
            |
            |【問題】次の${direction}に訳す
            |${question.prompt}
            |
            |【私の訳】
            |${written.trim()}
            |
            |【模範訳】
            |${question.answer}
            |
            |模範訳と言い回しがちがっても、意味が合っていて自然な${if (toEnglish) "英語" else "日本語"}なら正解にしてください。
            |次の3つを、短く日本語で教えてください。
            |1. 判定（正解／おしい／不正解）
            |2. まちがいや不自然なところと、その直し方
            |3. より自然な言い方（あれば）
        """.trimMargin()
    }
}
