package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.Passage
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionHistory
import com.makemestudy.core.model.QuestionType
import com.makemestudy.core.model.Skill
import java.time.Instant
import kotlin.random.Random
import kotlin.time.Duration.Companion.days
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

    private fun translation(id: String, type: QuestionType) = question(id).copy(type = type, choices = listOf("model"))

    @Test
    fun `単独の問題に、単語・長文・英訳和訳は出さない`() {
        val questions = listOf(question("grammar")) + reading("p1") +
            question("word").copy(type = QuestionType.VOCABULARY_EN_JA) +
            translation("s~ja-en", QuestionType.TRANSLATION_JA_EN)

        assertEquals(listOf("grammar"), pickIds(questions, emptyMap(), count = 5))
    }

    @Test
    fun `英訳和訳は、同じ文の英訳と和訳を同じ回に出さない`() {
        val questions = listOf(
            translation("a~ja-en", QuestionType.TRANSLATION_JA_EN),
            translation("a~en-ja", QuestionType.TRANSLATION_EN_JA),
            translation("b~ja-en", QuestionType.TRANSLATION_JA_EN),
            question("grammar"),
        )

        val picked = picker.pickTranslations(questions, emptyMap(), emptyMap(), 3, ratingsOf(STRONG), now, Random(1))

        assertEquals(2, picked.size)
        assertEquals(setOf("a", "b"), picked.map { QuestionIds.baseIdOf(it.id) }.toSet())
    }

    @Test
    fun `まちがえた問題も、予定日が来るまでは、ほかの問題がなくならないと出さない`() {
        val fresh = List(10) { question("new$it") }
        val questions = fresh + question("wrong") + question("correct")
        val history = mapOf(
            history("wrong", minutesAgo = 2 * DAY, lastCorrect = false),
            history("correct", minutesAgo = 3 * DAY, lastCorrect = true),
        )

        val ids = pickIds(questions, history, count = 12)

        assertEquals(fresh.map { it.id }.toSet(), ids.take(10).toSet())
        // ほかに出す問題がなければ、最後に見たのが古いほうから出す
        assertEquals(listOf("correct", "wrong"), ids.drop(10))
    }

    @Test
    fun `復習は、決めた間隔のわりに長くあいたものから出す`() {
        // due は間隔14日に対して15日、wrong は3日に対して4日あいている
        val questions = listOf(question("due"), question("wrong"))
        val history = mapOf(
            history("due", minutesAgo = 15 * DAY, lastCorrect = true),
            history("wrong", minutesAgo = 4 * DAY, lastCorrect = false),
        )

        assertEquals(listOf("wrong", "due"), pickIds(questions, history, count = 2))
    }

    @Test
    fun `復習の予定日が来た問題は、予定日がまだの問題より先に出す`() {
        // 1回正解 → 14日後が予定日。15日前に解いた問題は予定日が来ていて、2時間前に解いた問題はまだ
        val questions = listOf(question("notDue"), question("due"))
        val history = mapOf(
            history("notDue", minutesAgo = 120, lastCorrect = true),
            history("due", minutesAgo = 15 * DAY, lastCorrect = true),
        )

        assertEquals(listOf("due", "notDue"), pickIds(questions, history, count = 2))
    }

    @Test
    fun `続けて正解した回数が多いほど、次に出すまでの間隔が長い`() {
        // どちらも20日前に解いた。1回正解 → 14日後なので予定日が来ている。2回 → 45日後なのでまだ
        val questions = listOf(question("streak2"), question("streak1"))
        val history = mapOf(
            history("streak2", minutesAgo = 20 * DAY, lastCorrect = true, streak = 2),
            history("streak1", minutesAgo = 20 * DAY, lastCorrect = true, streak = 1),
        )

        assertEquals(listOf("streak1", "streak2"), pickIds(questions, history, count = 2))
    }

    @Test
    fun `復習待ちが少なければ新しい問題を、たまっていれば復習を多く出すが、どちらも必ず混ぜる`() {
        val fresh = List(300) { question("new-$it") }
        fun reviewsIn100(waiting: Int): Int {
            val reviews = List(waiting) { question("review-$it") }
            val history = reviews.associate { history(it.id, minutesAgo = 10 * DAY, lastCorrect = false) }
            return picker.pick(reviews + fresh, history, count = 100, ratingsOf(STRONG), now, Random(7))
                .count { it.id.startsWith("review") }
        }

        assertTrue("${reviewsIn100(5)}", reviewsIn100(5) <= 5)
        assertTrue("${reviewsIn100(300)}", reviewsIn100(300) in 50..80)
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
        val easy = List(5) { question("easy$it", level = 1) }
        val hard = List(5) { question("hard$it", level = 3) }

        // 文法が L3 の実力なら L3 が先に出る（単語の実力値は関係ない）
        val strong = mapOf(Skill.GRAMMAR to 3.0, Skill.VOCABULARY to 1.0)
        assertTrue(picker.pick(easy + hard, emptyMap(), count = 5, strong, now, Random(1)).all { it.level == 3 })

        // 文法が L1 の実力なら、L3 は難しすぎるので後に回る（単語の実力値が高くても関係ない）
        val weak = mapOf(Skill.GRAMMAR to 1.0, Skill.VOCABULARY to 3.0)
        assertTrue(picker.pick(easy + hard, emptyMap(), count = 5, weak, now, Random(1)).all { it.level == 1 })
    }

    @Test
    fun `さっと・しっかりには単語を出さない`() {
        val questions = listOf(question("word").copy(type = QuestionType.VOCABULARY_EN_JA), question("grammar"))

        assertEquals(listOf("grammar"), pickIds(questions, emptyMap(), count = 2))
    }

    private fun word(id: String, level: Int = 1) = question(id, level).copy(type = QuestionType.VOCABULARY_EN_JA)

    private fun memory(id: String, minutesAgo: Long, interval: kotlin.time.Duration, lastCorrect: Boolean = true) =
        id to WordMemory(
            questionId = id,
            repetitions = if (lastCorrect) 1 else 0,
            easiness = VocabularySchedule.INITIAL_EASINESS,
            interval = interval,
            lastAnsweredAt = now.minusSeconds(minutesAgo * 60),
            lastCorrect = lastCorrect,
        )

    private fun pickWordIds(questions: List<Question>, memories: Map<String, WordMemory>): List<String> {
        val history = memories.values.associate {
            it.questionId to QuestionHistory(it.questionId, 1, 1, it.lastAnsweredAt, it.lastCorrect, it.repetitions)
        }
        return picker.pickWords(questions, memories, history, 10, ratingsOf(STRONG), now, Random(3)).map { it.id }
    }

    @Test
    fun `単語の復習は、決めた間隔のわりに長くあいた順で、予定日がまだの単語は最後`() {
        val questions = listOf(word("notDue"), word("due"), word("wrong"), word("justWrong"), question("grammar"))
        val memories = mapOf(
            memory("notDue", minutesAgo = 2 * DAY, interval = 3.days),
            memory("due", minutesAgo = 5 * DAY, interval = 3.days),
            memory("wrong", minutesAgo = 2 * DAY, interval = 1.days, lastCorrect = false),
            memory("justWrong", minutesAgo = 15, interval = 1.days, lastCorrect = false),
        )

        assertEquals(listOf("wrong", "due", "notDue", "justWrong"), pickWordIds(questions, memories))
    }

    @Test
    fun `最近見た単語の逆向きは、新しい問題より後に回す`() {
        val reversed = "a" + ReverseVocabulary.REVERSE_SUFFIX
        val questions = listOf(word(reversed), word("b"), word("c"))
        val memories = mapOf(memory("a", minutesAgo = 60, interval = 3.days))

        assertEquals(reversed, pickWordIds(questions, memories).last())
    }

    @Test
    fun `並べ替えで見たばかりの文は、英訳和訳に出すのを後に回す`() {
        val questions = listOf(
            translation("wo~ja-en", QuestionType.TRANSLATION_JA_EN),
            translation("s~ja-en", QuestionType.TRANSLATION_JA_EN),
        )
        val history = mapOf(history("wo", minutesAgo = 60, lastCorrect = true))

        repeat(10) { seed ->
            val picked =
                picker.pickTranslations(questions, emptyMap(), history, 2, ratingsOf(STRONG), now, Random(seed))
            assertEquals(listOf("s~ja-en", "wo~ja-en"), picked.map { it.id })
        }
    }

    @Test
    fun `同じ単語の表と裏は同じ回に出さない`() {
        val questions = listOf(word("a"), word("a" + ReverseVocabulary.REVERSE_SUFFIX), word("b"))

        val picked = picker.pickWords(
            questions,
            emptyMap(),
            emptyMap(),
            count = 3,
            ratingsOf(STRONG),
            now,
            Random(1),
        ).map {
            it.id
        }

        assertEquals(2, picked.size)
        assertTrue("b" in picked)
    }

    @Test
    fun `単語は決まった数だけ選ぶ`() {
        val questions = List(30) { word("w$it") }

        assertEquals(10, picker.pickWords(questions, emptyMap(), emptyMap(), count = 10, ratingsOf(STRONG), now).size)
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
    fun `読解は、まちがえた本文も2週間は出さず、未読の本文を先に出す`() {
        val unread = List(5) { reading("new$it") }.flatten()
        val questions = reading("wrong") + unread + reading("done")
        val history = mapOf(
            history("done-0", minutesAgo = 12 * DAY, lastCorrect = true),
            history("wrong-0", minutesAgo = 10 * DAY, lastCorrect = true),
            history("wrong-1", minutesAgo = 10 * DAY, lastCorrect = false),
        )

        val picked = picker.pickPassages(questions, history, passageCount = 7, ratings = ratingsOf(STRONG), now = now)
            .map { it.passage?.id }.distinct()

        assertEquals(unread.map { it.passage?.id }.toSet(), picked.take(5).toSet())
        assertEquals(listOf("done", "wrong"), picked.drop(5))
    }

    @Test
    fun `読解の復習は、設問を1つでもまちがえた本文が先`() {
        val questions = reading("done") + reading("wrong")
        val history = mapOf(
            history("done-0", minutesAgo = 31 * DAY, lastCorrect = true),
            history("wrong-0", minutesAgo = 20 * DAY, lastCorrect = true),
            history("wrong-1", minutesAgo = 20 * DAY, lastCorrect = false),
        )

        val picked = picker.pickPassages(questions, history, passageCount = 2, ratings = ratingsOf(STRONG), now = now)

        assertEquals(listOf("wrong", "done"), picked.map { it.passage?.id }.distinct())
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
