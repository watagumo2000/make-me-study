package com.makemestudy.feature.quiz

import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationReviewRequestTest {

    @Test
    fun `問題・自分の訳・模範訳を入れて、採点を頼む`() {
        val question = Question(
            id = "s1-001~ja-en",
            type = QuestionType.TRANSLATION_JA_EN,
            level = 2,
            prompt = "ご質問があればお知らせください。",
            choices = listOf("Please let me know if you have any questions."),
            answerIndex = 0,
            explanation = "",
        )

        val text = TranslationReviewRequest.build(question, "  Please tell me if you have questions.\n")

        assertTrue(text.startsWith("英語の和文英訳の答えを採点してください。"))
        assertTrue("【問題】次の日本語を英語に訳す\nご質問があればお知らせください。" in text)
        assertTrue("【私の訳】\nPlease tell me if you have questions.\n" in text)
        assertTrue("【模範訳】\nPlease let me know if you have any questions." in text)
        assertTrue("自然な英語なら正解" in text)
    }
}
