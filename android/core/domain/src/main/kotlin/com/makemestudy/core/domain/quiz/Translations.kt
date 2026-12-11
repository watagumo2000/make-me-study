package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
import com.makemestudy.core.model.Sentence

/**
 * 英訳・和訳の問題を作る。1つの文から、英訳（日本語 → 英語）と和訳（英語 → 日本語）の2問ができる。
 *
 * - 文のリスト（[Sentence]）から作る
 * - 語順並べ替えの問題からも作る（日本語の文と、並べ終えた英文の組になっているので）
 *
 * 問題の id は、元の id に向き（[JA_EN_SUFFIX]、[EN_JA_SUFFIX]）をつけたもの（[QuestionIds]）。
 * 模範訳は [Question.choices] に1つだけ持つ。
 */
object Translations {
    const val JA_EN_SUFFIX = "~ja-en"
    const val EN_JA_SUFFIX = "~en-ja"

    /** 文 [sentence] から作る問題の id（英訳・和訳の順） */
    fun idsOf(sentence: Sentence): List<String> = listOf(sentence.id + JA_EN_SUFFIX, sentence.id + EN_JA_SUFFIX)

    /** [questions] に、語順並べ替えの問題と [sentences] から作った英訳・和訳の問題を足したもの */
    fun complete(questions: List<Question>, sentences: List<Sentence>): List<Question> {
        val fromWordOrder = questions.filter { it.type == QuestionType.WORD_ORDER }.map { question ->
            Source(question.id, question.answer, question.prompt, question.level, question.explanation, question.tags)
        }
        val fromSentences = sentences.map { sentence ->
            Source(
                sentence.id,
                sentence.english,
                sentence.japanese,
                sentence.level,
                sentence.note.orEmpty(),
                emptyList(),
            )
        }
        return questions + (fromWordOrder + fromSentences).flatMap { it.toQuestions() }
    }

    private data class Source(
        val id: String,
        val english: String,
        val japanese: String,
        val level: Int,
        val explanation: String,
        val tags: List<String>,
    ) {
        fun toQuestions(): List<Question> {
            val tags = (tags - "word-order" + "translation").distinct()
            return listOf(
                question(id + JA_EN_SUFFIX, QuestionType.TRANSLATION_JA_EN, prompt = japanese, model = english, tags),
                question(id + EN_JA_SUFFIX, QuestionType.TRANSLATION_EN_JA, prompt = english, model = japanese, tags),
            )
        }

        private fun question(id: String, type: QuestionType, prompt: String, model: String, tags: List<String>) =
            Question(
                id = id,
                type = type,
                level = level,
                prompt = prompt,
                choices = listOf(model),
                answerIndex = 0,
                explanation = explanation,
                tags = tags,
            )
    }
}
