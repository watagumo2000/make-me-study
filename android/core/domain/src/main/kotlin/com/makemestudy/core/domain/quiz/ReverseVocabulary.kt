package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
import kotlin.random.Random

/**
 * 単語の問題から、逆向きの問題を作る（英→日 の問題から 日→英 を、日→英 の問題から 英→日 を）。
 *
 * 単語カードの表と裏の両方を覚えられるようにするため。問題データに書くのは片方だけでよい。
 * 逆向きの問題は id が別（[REVERSE_SUFFIX] つき）なので、出題の予定（[VocabularySchedule]）も別々に進む。
 *
 * - 選択肢（正解以外の3つ）は、ほかの単語から選ぶ。日本語の意味の終わり方（「〜する」「〜な」など）で
 *   品詞をおおまかに見分けて、同じ品詞の単語を優先する（品詞がちがうと、見ただけで答えがわかるため）
 * - 同じレベルの単語を優先する
 * - 選び方は id から決まる（起動のたびに選択肢が変わらない）
 * - 逆向きの問題がすでにあれば（同じ単語の 英→日 と 日→英 が両方書いてあれば）作らない
 */
object ReverseVocabulary {
    const val REVERSE_SUFFIX = "~rev"

    private const val DISTRACTOR_COUNT = 3

    /** 逆向きの問題なら元の問題の id、そうでなければそのまま（表と裏を同じ単語として見るため） */
    fun baseIdOf(questionId: String): String = questionId.removeSuffix(REVERSE_SUFFIX)

    /** 単語1つの 英語と日本語の組 */
    private data class Pair(val english: String, val japanese: String, val level: Int) {
        val partOfSpeech: PartOfSpeech get() = PartOfSpeech.of(japanese)
    }

    private enum class PartOfSpeech {
        VERB,
        ADJECTIVE,
        ADVERB,
        NOUN,
        ;

        companion object {
            /** 日本語の意味の終わり方で、品詞をおおまかに見分ける */
            fun of(japanese: String): PartOfSpeech {
                // 「（値段が）手ごろな」のような補足のかっこを除き、「、」で並べた最初の意味で見る
                val word = japanese.replace(Regex("（[^）]*）|\\([^)]*\\)"), "").substringBefore('、').trim()
                return when {
                    word.endsWith("する") ||
                        word.endsWith("る") ||
                        word.endsWith("う") ||
                        word.endsWith("す") ||
                        word.endsWith("く") ||
                        word.endsWith("む") ||
                        word.endsWith("ぶ") ||
                        word.endsWith("つ") -> VERB
                    word.endsWith("な") || word.endsWith("い") || word.endsWith("の") || word.endsWith("的") -> ADJECTIVE
                    word.endsWith("に") || word.endsWith("と") -> ADVERB
                    else -> NOUN
                }
            }
        }
    }

    /** [questions] に、単語の逆向きの問題を足したもの */
    fun withReverses(questions: List<Question>): List<Question> {
        val words = questions.filter { it.type.isVocabulary }
        val pairs = words.map { it.toPair() }
        val existing = words.map { it.type to it.prompt.normalized() }.toSet()

        val reverses = words.mapNotNull { question ->
            val reverseType = question.type.reversed()
            val pair = question.toPair()
            val reversePrompt = if (reverseType == QuestionType.VOCABULARY_JA_EN) pair.japanese else pair.english
            if ((reverseType to reversePrompt.normalized()) in existing) return@mapNotNull null
            reverseOf(question, pair, pairs)
        }
        return questions + reverses
    }

    private fun reverseOf(question: Question, pair: Pair, pairs: List<Pair>): Question? {
        val reverseType = question.type.reversed()
        val toEnglish = reverseType == QuestionType.VOCABULARY_JA_EN
        fun Pair.answerSide() = if (toEnglish) english else japanese

        val random = Random(question.id.hashCode())
        val candidates = pairs
            .filter { it.english.normalized() != pair.english.normalized() && it.japanese != pair.japanese }
            .distinctBy { it.answerSide().normalized() }
            .shuffled(random)
            .sortedWith(
                compareBy(
                    { it.partOfSpeech != pair.partOfSpeech },
                    { kotlin.math.abs(it.level - pair.level) },
                ),
            )
        val distractors = candidates.map { it.answerSide() }.take(DISTRACTOR_COUNT)
        if (distractors.size < DISTRACTOR_COUNT) return null

        return Question(
            id = question.id + REVERSE_SUFFIX,
            type = reverseType,
            level = question.level,
            prompt = if (toEnglish) pair.japanese else pair.english,
            choices = listOf(pair.answerSide()) + distractors,
            answerIndex = 0,
            explanation = question.explanation,
            tags = question.tags,
        )
    }

    private fun Question.toPair(): Pair = when (type) {
        QuestionType.VOCABULARY_EN_JA -> Pair(english = prompt, japanese = answer, level = level)
        else -> Pair(english = answer, japanese = prompt, level = level)
    }

    private val QuestionType.isVocabulary: Boolean
        get() = this == QuestionType.VOCABULARY_EN_JA || this == QuestionType.VOCABULARY_JA_EN

    private fun QuestionType.reversed(): QuestionType =
        if (this == QuestionType.VOCABULARY_EN_JA) QuestionType.VOCABULARY_JA_EN else QuestionType.VOCABULARY_EN_JA

    private fun String.normalized(): String = trim().lowercase()
}
