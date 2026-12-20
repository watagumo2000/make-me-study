package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.AnswerRecord
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.model.Skill
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillRatingTest {

    private val calculator = SkillLevelCalculator()
    private val start = Instant.parse("2026-12-10T00:00:00Z")

    private fun question(id: String, level: Int, type: QuestionType = QuestionType.SENTENCE_COMPLETION) = Question(
        id = id,
        type = type,
        level = level,
        prompt = "prompt $id",
        choices = listOf("a", "b", "c", "d"),
        answerIndex = 0,
        explanation = "",
    )

    /** [results] の順に、1分おきに [question] へ答えた記録 */
    private fun answers(question: Question, results: List<Boolean>) = results.mapIndexed { i, correct ->
        AnswerRecord(question.id, start.plusSeconds(i * 60L), correct, RecoveryTier.SMALL)
    }

    @Test
    fun `同じレベルの問題には約7割、1つ上なら約3割正解すると予想する`() {
        assertEquals(0.73, SkillRating.expectedCorrect(rating = 2.0, level = 2), 0.01)
        assertEquals(0.27, SkillRating.expectedCorrect(rating = 2.0, level = 3), 0.01)
        assertEquals(0.95, SkillRating.expectedCorrect(rating = 2.0, level = 1), 0.01)
    }

    @Test
    fun `正解すると上がり、まちがえると下がる。予想外の結果ほど大きく動く`() {
        val rating = 2.0
        val answers = SkillRating.WARMUP_ANSWERS

        val easyCorrect = SkillRating.updated(rating, answers, level = 1, correct = true) - rating
        val hardCorrect = SkillRating.updated(rating, answers, level = 3, correct = true) - rating
        val easyWrong = SkillRating.updated(rating, answers, level = 1, correct = false) - rating

        assertTrue(easyCorrect > 0 && hardCorrect > easyCorrect)
        assertTrue(easyWrong < 0 && -easyWrong > hardCorrect)
    }

    @Test
    fun `解き始めは大きく動き、慣れてくると小さく動く`() {
        val early = SkillRating.updated(1.2, answers = 0, level = 1, correct = false)
        val later = SkillRating.updated(1.2, answers = SkillRating.WARMUP_ANSWERS, level = 1, correct = false)

        assertTrue(1.2 - early > 1.2 - later)
    }

    @Test
    fun `実力値は下限と上限の間に収まる`() {
        assertEquals(SkillRating.MIN, SkillRating.updated(SkillRating.MIN, 0, level = 1, correct = false), 0.0)
        assertEquals(SkillRating.MAX, SkillRating.updated(SkillRating.MAX, 0, level = 1, correct = true), 0.0)
    }

    @Test
    fun `難しすぎる問題は出さず、ちょうどよい問題がいちばん出やすい`() {
        assertFalse(SkillRating.isWithinReach(rating = 1.2, level = 3))
        assertTrue(SkillRating.isWithinReach(rating = 1.2, level = 2))
        assertTrue(SkillRating.fit(2.0, level = 2) > SkillRating.fit(2.0, level = 1))
        // 実力より下の問題も、0 にはならない（ほかに出す問題がなくなったときのため）
        assertTrue(SkillRating.fit(4.0, level = 1) > 0.0)
    }

    @Test
    fun `何も解いていなければ、どの分野も L1 から始まる`() {
        val levels = calculator.calculate(emptyList(), emptyMap())

        assertEquals(Skill.entries.toSet(), levels.keys)
        levels.values.forEach {
            assertEquals(1, it.level)
            assertEquals(0, it.answers)
        }
    }

    /** ちがう問題に1問ずつ、1分おきに答えた記録。[startMinute] 分から始める */
    private fun answerEach(questions: List<Question>, correct: Boolean, startMinute: Int) =
        questions.mapIndexed { i, question ->
            AnswerRecord(question.id, start.plusSeconds((startMinute + i) * 60L), correct, RecoveryTier.SMALL)
        }

    @Test
    fun `正解を続けるとレベルが上がり、まちがいを続けると下がる`() {
        val l1 = List(50) { question("l1-$it", level = 1) }
        val l2 = List(40) { question("l2-$it", level = 2) }
        val all = (l1 + l2).associateBy { it.id }
        val climbing = answerEach(l1.take(20), correct = true, startMinute = 0) +
            answerEach(l2, correct = true, startMinute = 60)

        val up = calculator.calculate(climbing, all).getValue(Skill.GRAMMAR)
        assertEquals(60, up.answers)
        assertTrue("rating=${up.rating}", up.level >= 2)

        val falling = climbing + answerEach(l1.drop(20), correct = false, startMinute = 120)
        val down = calculator.calculate(falling, all).getValue(Skill.GRAMMAR)
        assertTrue("rating=${down.rating}", down.rating < up.rating && down.level == 1)
    }

    @Test
    fun `同じ問題を何度も解き直しても、新しい問題を解いたときほど実力は上がらない`() {
        val questions = List(20) { question("q$it", level = 2) }
        val fresh = calculator.calculate(answerEach(questions, true, 0), questions.associateBy { it.id })
        val repeated = calculator.calculate(answers(questions[0], List(20) { true }), mapOf("q0" to questions[0]))

        val gain = fresh.getValue(Skill.GRAMMAR).rating - SkillRating.INITIAL
        val repeatedGain = repeated.getValue(Skill.GRAMMAR).rating - SkillRating.INITIAL
        assertTrue("$gain $repeatedGain", repeatedGain > 0 && repeatedGain < gain * 0.6)
    }

    @Test
    fun `分野ごとに別々に計算し、データにない問題の記録は飛ばす`() {
        val vocabulary = question("v", level = 1, type = QuestionType.VOCABULARY_EN_JA)
        val records = answers(vocabulary, List(10) { true }) +
            AnswerRecord("deleted", start, correct = false, tier = RecoveryTier.SMALL)

        val levels = calculator.calculate(records, mapOf("v" to vocabulary))

        assertEquals(10, levels.getValue(Skill.VOCABULARY).answers)
        assertTrue(levels.getValue(Skill.VOCABULARY).rating > SkillRating.INITIAL)
        assertEquals(SkillRating.INITIAL, levels.getValue(Skill.GRAMMAR).rating, 0.0)
        assertEquals(0, levels.getValue(Skill.READING).answers)
    }
}
