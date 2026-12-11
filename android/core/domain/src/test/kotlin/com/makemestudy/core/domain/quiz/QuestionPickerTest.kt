package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.Passage
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionHistory
import com.makemestudy.core.model.QuestionType
import com.makemestudy.core.model.Skill
import java.time.Instant
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionPickerTest {

    private val picker = QuestionPicker()
    private val now = Instant.parse("2026-12-10T00:00:00Z")

    private fun question(id: String, level: Int = 1) = Question(
        id = id,
        type = QuestionType.SENTENCE_COMPLETION,
        level = level,
        prompt = "prompt $id",
        choices = listOf("a", "b", "c", "d"),
        answerIndex = 0,
        explanation = "",
    )

    private fun reading(passageId: String, questionCount: Int = 3, level: Int = 1): List<Question> {
        val passage = Passage(passageId, level, title = "Email", text = "text $passageId", questionCount)
        return List(questionCount) { i ->
            question("$passageId-$i", level).copy(type = QuestionType.READING_COMPREHENSION, passage = passage)
        }
    }

    private fun history(id: String, minutesAgo: Long, lastCorrect: Boolean, streak: Int = if (lastCorrect) 1 else 0) =
        id to QuestionHistory(
            questionId = id,
            attempts = maxOf(streak, 1),
            correctCount = streak,
            lastAnsweredAt = now.minusSeconds(minutesAgo * 60),
            lastCorrect = lastCorrect,
            correctStreak = streak,
        )

    private fun pickIds(
        questions: List<Question>,
        history: Map<String, QuestionHistory>,
        count: Int,
        rating: Double = STRONG,
    ) = picker.pick(questions, history, count, ratingsOf(rating), now, Random(42)).map { it.id }

    private fun ratingsOf(rating: Double) = Skill.entries.associateWith { rating }

    @Test
    fun `まちがえた問題、未出題、正解済みの順に選ぶ`() {
        val questions = listOf(question("correct"), question("new"), question("wrong"))
        val history = mapOf(
            history("correct", minutesAgo = 120, lastCorrect = true),
            history("wrong", minutesAgo = 120, lastCorrect = false),
        )

        assertEquals(listOf("wrong", "new", "correct"), pickIds(questions, history, count = 3))
    }

    @Test
    fun `直近に解いた問題はまちがえていても後回しにする`() {
        val questions = listOf(question("justNow"), question("new"))
        val history = mapOf(history("justNow", minutesAgo = 5, lastCorrect = false))

        assertEquals(listOf("new", "justNow"), pickIds(questions, history, count = 2))
    }

    @Test
    fun `復習の予定日が来た問題は、予定日がまだの問題より先に出す`() {
        // 1回正解 → 1日後が予定日。2日前に解いた問題は予定日が来ていて、2時間前に解いた問題はまだ
        val questions = listOf(question("notDue"), question("due"))
        val history = mapOf(
            history("notDue", minutesAgo = 120, lastCorrect = true),
            history("due", minutesAgo = 2 * DAY, lastCorrect = true),
        )

        assertEquals(listOf("due", "notDue"), pickIds(questions, history, count = 2))
    }

    @Test
    fun `続けて正解した回数が多いほど、次に出すまでの間隔が長い`() {
        // どちらも10日前に解いた。3回続けて正解 → 7日後なので予定日が来ている。4回 → 14日後なのでまだ
        val questions = listOf(question("streak4"), question("streak3"))
        val history = mapOf(
            history("streak4", minutesAgo = 10 * DAY, lastCorrect = true, streak = 4),
            history("streak3", minutesAgo = 10 * DAY, lastCorrect = true, streak = 3),
        )

        assertEquals(listOf("streak3", "streak4"), pickIds(questions, history, count = 2))
    }

    @Test
    fun `復習と新しい問題を混ぜて出す`() {
        val reviews = List(20) { question("review-$it") }
        val fresh = List(20) { question("new-$it") }
        val history = reviews.associate { history(it.id, minutesAgo = 2 * DAY, lastCorrect = true) }

        val picked = picker.pick(reviews + fresh, history, count = 10, ratingsOf(STRONG), now, Random(7)).map { it.id }

        // 10問のうち、どちらかだけにならない
        assertTrue(picked.toString(), picked.count { it.startsWith("review") } in 2..8)
    }

    @Test
    fun `まちがえた問題は、予定日の来た復習よりも先に出し直す`() {
        val questions = listOf(question("due"), question("wrong"))
        val history = mapOf(
            history("due", minutesAgo = 2 * DAY, lastCorrect = true),
            history("wrong", minutesAgo = 60, lastCorrect = false),
        )

        assertEquals(listOf("wrong", "due"), pickIds(questions, history, count = 2))
    }

    @Test
    fun `予定日がまだの問題は、予定日が近い順`() {
        val questions = listOf(question("newer"), question("older"))
        val history = mapOf(
            history("newer", minutesAgo = 60, lastCorrect = true),
            history("older", minutesAgo = 600, lastCorrect = true),
        )

        assertEquals(listOf("older", "newer"), pickIds(questions, history, count = 2))
    }

    @Test
    fun `今の実力では難しすぎる問題は、ほかの問題がなくなってから出す`() {
        val questions = listOf(question("hard", level = 3), question("easy", level = 1))

        assertEquals(listOf("easy", "hard"), pickIds(questions, emptyMap(), count = 2, rating = 1.2))
    }

    @Test
    fun `未出題の問題は、実力値に合うレベルが出やすい`() {
        val questions = (1..3).flatMap { level -> List(30) { question("L$level-$it", level) } }
        fun firstLevels(rating: Double) = (0 until 200).map { seed ->
            picker.pick(questions, emptyMap(), count = 1, ratingsOf(rating), now, Random(seed)).single().level
        }

        // 始めたばかり（L1）なら L1 が中心で、L2 がたまに出る。L3 は出ない
        val beginner = firstLevels(1.2).groupingBy { it }.eachCount()
        assertTrue("$beginner", beginner.getValue(1) > 150)
        assertTrue("$beginner", (beginner[2] ?: 0) in 1..50)
        assertEquals(null, beginner[3])

        // L2 の真ん中くらいなら、L2 と L3 が中心で、L1 はほとんど出ない
        val middle = firstLevels(2.5).groupingBy { it }.eachCount()
        assertTrue("$middle", (middle[1] ?: 0) < 20)
        assertTrue("$middle", middle.getValue(2) > 50 && middle.getValue(3) > 50)
    }

    @Test
    fun `実力値は分野ごとに見る`() {
        val vocabulary = List(5) { question("v$it", level = 3).copy(type = QuestionType.VOCABULARY_EN_JA) }
        val grammar = List(5) { question("g$it", level = 3) }
        val ratings = mapOf(Skill.VOCABULARY to 3.0, Skill.GRAMMAR to 1.0)

        val picked = picker.pick(vocabulary + grammar, emptyMap(), count = 5, ratings, now, Random(1))

        // 単語は L3 が実力に合うので先に出て、文法の L3 は難しすぎるので後に回る
        assertTrue(picked.all { it.type == QuestionType.VOCABULARY_EN_JA })
    }

    @Test
    fun `問題が足りなければあるだけ返し、同じ問題は2回入らない`() {
        val questions = listOf(question("a"), question("b"))

        val picked = pickIds(questions, emptyMap(), count = 5)

        assertEquals(2, picked.size)
        assertEquals(picked.toSet().size, picked.size)
    }

    @Test
    fun `シャッフルしても正解の位置を正しく追跡する`() {
        val q = question("q").copy(choices = listOf("right", "w1", "w2", "w3"), answerIndex = 0)

        repeat(20) { seed ->
            val presented = q.present(Random(seed))
            assertEquals("right", presented.choices[presented.correctIndex])
            assertTrue(presented.isCorrect(presented.correctIndex))
            assertEquals(q.choices.toSet(), presented.choices.toSet())
        }
    }

    @Test
    fun `単独の問題を選ぶときは、読解問題を含めない`() {
        val questions = reading("p1") + question("single")

        assertEquals(listOf("single"), pickIds(questions, emptyMap(), count = 3))
    }

    @Test
    fun `読解は本文ごとに、設問をすべてデータの順で選ぶ`() {
        val questions = reading("p1") + reading("p2") + question("single")

        val picked = picker.pickPassages(
            questions,
            emptyMap(),
            passageCount = 1,
            ratings = ratingsOf(STRONG),
            now = now,
        )

        assertEquals(3, picked.size)
        assertEquals(1, picked.map { it.passage?.id }.toSet().size)
        assertEquals(picked.sortedBy { it.id }, picked)
    }

    @Test
    fun `読解は、設問を1つでもまちがえた本文、未読、正解済みの順に選ぶ`() {
        val questions = reading("done") + reading("new") + reading("wrong")
        val history = mapOf(
            history("done-0", minutesAgo = 120, lastCorrect = true),
            history("done-1", minutesAgo = 120, lastCorrect = true),
            history("wrong-0", minutesAgo = 120, lastCorrect = true),
            history("wrong-1", minutesAgo = 120, lastCorrect = false),
        )

        val picked = picker.pickPassages(questions, history, passageCount = 3, ratings = ratingsOf(STRONG), now = now)

        assertEquals(listOf("wrong", "new", "done"), picked.map { it.passage?.id }.distinct())
    }

    @Test
    fun `読解も、直近に読んだ本文は後に回し、難しすぎる本文はさらに後に回す`() {
        val questions = reading("hard", level = 3) + reading("recent") + reading("old")
        val history = mapOf(
            history("recent-0", minutesAgo = 5, lastCorrect = false),
            history("old-0", minutesAgo = 120, lastCorrect = true),
        )

        val picked = picker.pickPassages(questions, history, passageCount = 3, ratings = ratingsOf(1.2), now = now)

        assertEquals(listOf("old", "recent", "hard"), picked.map { it.passage?.id }.distinct())
    }

    private companion object {
        const val DAY = 24 * 60L

        /** L1 の問題もちょうどよく出せる実力値（L1〜L2 の問題がどれも「出してよい」範囲に入る） */
        const val STRONG = 1.5
    }
}
