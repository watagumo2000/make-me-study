package com.makemestudy.feature.quiz

import com.makemestudy.core.domain.quiz.PresentedQuestion
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningSpeechTest {

    private val voices = listOf(
        VoiceOption("en-us-x-iol-local", "US"),
        VoiceOption("en-us-x-sfg-local", "US"),
        VoiceOption("en-US-language", "US"),
        VoiceOption("en-gb-x-rjs-local", "GB"),
        VoiceOption("en-au-x-aub-local", "AU"),
        VoiceOption("en-in-x-ena-local", "IN"),
    )

    @Test
    fun `質問のあと、別の人が記号と返事を、画面の並びの順に読む`() {
        val question = Question(
            id = "l",
            type = QuestionType.LISTENING_RESPONSE,
            level = 1,
            prompt = "Where is it?",
            choices = listOf("Here.", "Today.", "Yes."),
            answerIndex = 0,
            explanation = "",
        )
        val script = PresentedQuestion(question, listOf("Yes.", "Here.", "Today."), correctIndex = 1).listeningScript()

        assertEquals(listOf("Where is it?", "A.", "Yes.", "B.", "Here.", "C.", "Today."), script.map { it.text })
        assertEquals(listOf(0, 1, 1, 1, 1, 1, 1), script.map { it.speaker })
    }

    @Test
    fun `話し手ごとにちがう声を選び、同じ seed なら端末が返す順が変わっても同じ声になる`() {
        repeat(200) { seed ->
            val cast = VoiceCasting.cast(voices, speakers = 2, seed = seed)
            assertNotEquals(cast[0], cast[1])
            assertEquals(cast, VoiceCasting.cast(voices.reversed(), speakers = 2, seed = seed))
        }
    }

    @Test
    fun `TOEIC のアクセントをまんべんなく使い、ほかの国の声や重複する声は使わない`() {
        val used = (0 until 200).flatMap { VoiceCasting.cast(voices, speakers = 2, seed = it) }.toSet()

        assertEquals(setOf("US", "GB", "AU"), used.map { it.country }.toSet())
        assertTrue(used.none { it.name == "en-US-language" })
    }

    @Test
    fun `声が足りなければ同じ声を使い、1つもなければ空`() {
        val one = VoiceOption("en-US-language", "US")

        assertEquals(listOf(one, one), VoiceCasting.cast(listOf(one), speakers = 2, seed = 1))
        assertEquals(emptyList<VoiceOption>(), VoiceCasting.cast(emptyList(), speakers = 2, seed = 1))
    }

    @Test
    fun `レベルが上がるほど速く読む`() {
        val rates = (1..4).map { level -> listeningRate(level, seed = 7) }

        assertEquals(rates.sorted(), rates)
        assertEquals(4, rates.toSet().size)
    }
}
