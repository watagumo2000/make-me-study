package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * 問題を解くのにかかる目安の時間を見積もる。報酬はこの時間に比例する。
 *
 * | 種類 | 目安 |
 * |---|---|
 * | 単語 | 12秒 |
 * | 短文穴埋め（Part 5） | 8秒 ＋ 問題文1語につき1秒 |
 * | 語順並べ替え | 12秒 ＋ 語句1つにつき3秒 |
 * | 長文穴埋め（Part 6） | 本文を読む時間 ÷ 設問の数 ＋ 20秒 |
 * | 読解（Part 7） | 本文を読む時間 ÷ 設問の数 ＋ 30秒 |
 * | 英訳（日本語 → 英語） | 15秒 ＋ 英文1語につき4秒（考えて打つ時間） |
 * | 和訳（英語 → 日本語） | 10秒 ＋ 英文1語につき2.5秒 |
 * | 応答問題（Part 2） | 10秒 ＋ 質問と選択肢の1語につき0.5秒（聞く時間） |
 *
 * 本文は1語0.6秒（1分に100語）で読むとする。レベルが上がるほど時間を長く見積もる（L2 は1.15倍など）。
 */
object SolveTimeEstimator {

    fun estimate(question: Question): Duration {
        val base = when (question.type) {
            QuestionType.VOCABULARY_EN_JA, QuestionType.VOCABULARY_JA_EN -> VOCABULARY
            QuestionType.SENTENCE_COMPLETION -> SENTENCE_BASE + SENTENCE_PER_WORD * wordCount(question.prompt)
            QuestionType.WORD_ORDER -> WORD_ORDER_BASE + WORD_ORDER_PER_TOKEN * question.choices.size
            QuestionType.TEXT_COMPLETION -> passageShare(question) + TEXT_COMPLETION_PER_BLANK
            QuestionType.READING_COMPREHENSION -> passageShare(question) + READING_PER_QUESTION
            QuestionType.LISTENING_RESPONSE ->
                LISTENING_BASE + LISTENING_PER_WORD * (wordCount(question.prompt) + question.choices.sumOf(::wordCount))
            QuestionType.TRANSLATION_JA_EN -> TO_ENGLISH_BASE + TO_ENGLISH_PER_WORD * wordCount(question.answer)
            QuestionType.TRANSLATION_EN_JA -> TO_JAPANESE_BASE + TO_JAPANESE_PER_WORD * wordCount(question.prompt)
        }
        return (base.inWholeMilliseconds * levelPercent(question.level) / 100).milliseconds
    }

    /** 本文を読む時間を、設問の数で分けたもの */
    private fun passageShare(question: Question): Duration {
        val passage = checkNotNull(question.passage) { "${question.id}: 長文の問題に本文がない" }
        val readingTime = READING_PER_WORD * wordCount(passage.text)
        return readingTime / passage.questionCount.coerceAtLeast(1)
    }

    private fun wordCount(text: String): Int = text.split(WHITESPACE).count { it.isNotBlank() }

    private fun levelPercent(level: Int): Int = when {
        level <= 1 -> 100
        level == 2 -> 115
        level == 3 -> 130
        else -> 150
    }

    private val WHITESPACE = Regex("\\s+")
    private val VOCABULARY = 12.seconds
    private val SENTENCE_BASE = 8.seconds
    private val SENTENCE_PER_WORD = 1.seconds
    private val WORD_ORDER_BASE = 12.seconds
    private val WORD_ORDER_PER_TOKEN = 3.seconds
    private val READING_PER_WORD = 600.milliseconds
    private val TEXT_COMPLETION_PER_BLANK = 20.seconds
    private val READING_PER_QUESTION = 30.seconds
    private val LISTENING_BASE = 10.seconds
    private val LISTENING_PER_WORD = 500.milliseconds
    private val TO_ENGLISH_BASE = 15.seconds
    private val TO_ENGLISH_PER_WORD = 4.seconds
    private val TO_JAPANESE_BASE = 10.seconds
    private val TO_JAPANESE_PER_WORD = 2500.milliseconds
}
