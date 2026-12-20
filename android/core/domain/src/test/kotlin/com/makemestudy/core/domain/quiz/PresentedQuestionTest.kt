package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresentedQuestionTest {

    private val wordOrder = Question(
        id = "w",
        type = QuestionType.WORD_ORDER,
        level = 1,
        prompt = "私はその本を読んだことがある。",
        // 同じ語（the）が2回出てもよい
        choices = listOf("I", "have", "read", "the", "book", "the", "teacher", "gave", "me."),
        answerIndex = 0,
        explanation = "",
    )

    @Test
    fun `並べ替えは、最初から正しい順にならないようシャッフルする`() {
        repeat(50) { seed ->
            assertNotEquals(wordOrder.wordOrderTokens(), wordOrder.present(Random(seed)).choices)
        }
    }

    @Test
    fun `並べ替えは、語句の並びで答え合わせする（同じ語はどちらの位置でもよい）`() {
        val presented = wordOrder.present(Random(1))
        val order = presented.orderOf(wordOrder.wordOrderTokens())

        assertTrue(presented.isCorrectOrder(order))
        assertFalse(presented.isCorrectOrder(order.reversed()))
        assertFalse(presented.isCorrectOrder(order.dropLast(1)))
    }

    /** [words] の順になるよう、シャッフル後の位置を選ぶ */
    private fun PresentedQuestion.orderOf(words: List<String>): List<Int> {
        val used = mutableSetOf<Int>()
        return words.map { word ->
            choices.indices.first { it !in used && choices[it] == word }.also { used += it }
        }
    }

    @Test
    fun `並べ替えの語句には、順番のヒントになる大文字と記号をつけない`() {
        val question = wordOrder.copy(choices = listOf("The", "shop", "in", "Kyoto", "is", "closed", "now."))

        assertEquals(listOf("the", "shop", "in", "Kyoto", "is", "closed", "now"), question.wordOrderTokens())
        assertEquals(".", question.present().endMark)
        assertEquals("The shop in Kyoto is closed now.", question.answer)
        // I は文のどこでも大文字。It や If は小文字にする
        fun first(word: String) = wordOrder.copy(choices = listOf(word, "a", "b?")).wordOrderTokens().first()
        assertEquals(listOf("I", "I'm", "I'd", "it", "if"), listOf("I", "I'm", "I'd", "It", "If").map(::first))
    }

    @Test
    fun `並べ替えは、ほかの正しい並びも正解にする`() {
        val presented = wordOrder.copy(
            choices = listOf("My", "mother", "drinks", "coffee", "every", "morning."),
            alternatives = listOf("every morning my mother drinks coffee"),
        ).present(Random(1))

        fun isCorrect(sentence: String) = presented.isCorrectOrder(presented.orderOf(sentence.split(" ")))
        assertTrue(isCorrect("my mother drinks coffee every morning"))
        assertTrue(isCorrect("every morning my mother drinks coffee"))
        assertFalse(isCorrect("my mother every morning coffee drinks"))
    }

    @Test
    fun `並べ替えの正解は、正しい順につないだ文`() {
        assertEquals("I have read the book the teacher gave me.", wordOrder.answer)
    }
}
