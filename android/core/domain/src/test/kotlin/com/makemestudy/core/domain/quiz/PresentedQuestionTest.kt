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
    fun `選択肢の意味は、シャッフルしても元の選択肢についてくる`() {
        val question = Question(
            id = "q",
            type = QuestionType.SENTENCE_COMPLETION,
            level = 1,
            prompt = "I was tired, _____ I went to bed.",
            choices = listOf("so", "but", "or", "because"),
            answerIndex = 0,
            explanation = "",
            choiceNotes = listOf("だから", "しかし", "", "～なので"),
        )
        val notes = mapOf("so" to "だから", "but" to "しかし", "or" to null, "because" to "～なので")

        repeat(10) { seed ->
            val presented = question.present(Random(seed))
            presented.choices.forEachIndexed { i, choice -> assertEquals(notes[choice], presented.noteOf(i)) }
        }
        assertEquals("I was tired, so I went to bed.", question.completedSentence)
        assertEquals(null, question.copy(choiceNotes = emptyList()).present().noteOf(0))
    }

    @Test
    fun `ほかの正しい並びは、文の形にして見せる`() {
        val question = wordOrder.copy(alternatives = listOf("the book I have read"))

        assertEquals(listOf("The book I have read."), question.alternativeSentences)
    }

    @Test
    fun `並べ替えの正解は、正しい順につないだ文`() {
        assertEquals("I have read the book the teacher gave me.", wordOrder.answer)
    }
}
