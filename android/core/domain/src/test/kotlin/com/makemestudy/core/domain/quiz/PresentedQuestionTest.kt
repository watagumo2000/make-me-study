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
            assertNotEquals(wordOrder.choices, wordOrder.present(Random(seed)).choices)
        }
    }

    @Test
    fun `並べ替えは、語句の並びで答え合わせする（同じ語はどちらの位置でもよい）`() {
        val presented = wordOrder.present(Random(1))
        // 正しい順になるよう、シャッフル後の位置を選んでいく
        val used = mutableSetOf<Int>()
        val order = wordOrder.choices.map { word ->
            presented.choices.indices.first { it !in used && presented.choices[it] == word }.also { used += it }
        }

        assertTrue(presented.isCorrectOrder(order))
        assertFalse(presented.isCorrectOrder(order.reversed()))
        assertFalse(presented.isCorrectOrder(order.dropLast(1)))
    }

    @Test
    fun `並べ替えの正解は、正しい順につないだ文`() {
        assertEquals("I have read the book the teacher gave me.", wordOrder.answer)
    }
}
