package com.makemestudy.feature.quiz

import com.makemestudy.core.domain.quiz.TranslationScore
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType

/**
 * 英訳・和訳の答えを Claude（ほかのアプリ）に採点してもらうための文。共有メニューで送る。
 * 模範訳と言い回しがちがっても正しい訳は多いので、点数と直し方を聞く。
 * 点の基準はアプリの画面と同じもの（[TranslationScore.Band]）を伝えるので、返ってきた点をそのまま入れられる。
 */
object TranslationReviewRequest {
    fun build(question: Question, written: String): String {
        val toEnglish = question.type == QuestionType.TRANSLATION_JA_EN
        val kind = if (toEnglish) "和文英訳" else "英文和訳"
        val direction = if (toEnglish) "日本語を英語" else "英語を日本語"
        val criteria = TranslationScore.Band.entries.joinToString("\n") { "- ${it.label()}：${it.description}" }
        return """
            |英語の${kind}の答えを10点満点で採点してください。TOEIC 700点を目指して勉強しています。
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
            |模範訳と言い回しがちがっても、意味が合っていて自然な${if (toEnglish) "英語" else "日本語"}なら減点しないでください。
            |
            |【点数の基準】
            |$CRITERIA
            |
            |次の3つを、短く日本語で教えてください。
            |1. 点数（1〜10の整数）
            |2. まちがいや不自然なところと、その直し方
            |3. より自然な言い方（あれば）
        """.trimMargin().replace(CRITERIA, criteria)
    }

    /** 基準は複数行なので、trimMargin で行頭をそろえたあとに差し込む */
    private const val CRITERIA = "<criteria>"
}

/** 「9〜10点」「6点」 */
internal fun TranslationScore.Band.label(): String =
    if (scores.first == scores.last) "${scores.first}点" else "${scores.first}〜${scores.last}点"
