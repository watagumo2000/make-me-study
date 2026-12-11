package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
import com.makemestudy.core.model.Sentence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationsTest {

    private val wordOrder = Question(
        id = "wo-001",
        type = QuestionType.WORD_ORDER,
        level = 1,
        prompt = "私は京都に行ったことがありません。",
        choices = listOf("I", "have", "never", "been", "to", "Kyoto."),
        answerIndex = 0,
        explanation = "have never been to ～",
        tags = listOf("grammar", "word-order"),
    )

    private val sentence = Sentence(
        id = "s1-001",
        english = "Please let me know if you have any questions.",
        japanese = "ご質問があればお知らせください。",
        level = 2,
        note = "メールの結び",
    )

    @Test
    fun `文から英訳と和訳の2問を作る`() {
        val all = Translations.complete(emptyList(), listOf(sentence))

        assertEquals(listOf("s1-001~ja-en", "s1-001~en-ja"), all.map { it.id })
        val toEnglish = all.first { it.type == QuestionType.TRANSLATION_JA_EN }
        assertEquals("ご質問があればお知らせください。", toEnglish.prompt)
        assertEquals("Please let me know if you have any questions.", toEnglish.answer)
        assertEquals("メールの結び", toEnglish.explanation)
        assertEquals(2, toEnglish.level)
        val toJapanese = all.first { it.type == QuestionType.TRANSLATION_EN_JA }
        assertEquals("Please let me know if you have any questions.", toJapanese.prompt)
        assertEquals("ご質問があればお知らせください。", toJapanese.answer)
        assertEquals(Translations.idsOf(sentence), all.map { it.id })
    }

    @Test
    fun `語順並べ替えの問題からも作り、元の問題は残す`() {
        val all = Translations.complete(listOf(wordOrder), emptyList())

        assertEquals(listOf("wo-001", "wo-001~ja-en", "wo-001~en-ja"), all.map { it.id })
        val toEnglish = all.first { it.type == QuestionType.TRANSLATION_JA_EN }
        assertEquals("I have never been to Kyoto.", toEnglish.answer)
        assertEquals("have never been to ～", toEnglish.explanation)
        assertTrue("translation" in toEnglish.tags)
        assertFalse("word-order" in toEnglish.tags)
    }

    @Test
    fun `同じ文の英訳と和訳は、元の id が同じ`() {
        val ids = Translations.idsOf(sentence).map(QuestionIds::baseIdOf).toSet()

        assertEquals(setOf("s1-001"), ids)
    }

    @Test
    fun `訳は模範訳の4割以上の長さを書けば答え合わせできる`() {
        val model = "I have never been to Kyoto." // 空白を除いて22文字 → 9文字以上

        assertFalse(TranslationAttempt.isEnough("", model))
        assertFalse(TranslationAttempt.isEnough("   I  have", model))
        assertTrue(TranslationAttempt.isEnough("I never went", model))
    }
}
