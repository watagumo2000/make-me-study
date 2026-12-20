package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
import com.makemestudy.core.model.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReverseVocabularyTest {

    private fun enJa(id: String, english: String, japanese: String, level: Int = 1) = Question(
        id = id,
        type = QuestionType.VOCABULARY_EN_JA,
        level = level,
        prompt = english,
        choices = listOf(japanese, "ダミー1", "ダミー2", "ダミー3"),
        answerIndex = 0,
        explanation = "$english は「$japanese」",
        tags = listOf("vocabulary"),
    )

    private fun jaEn(id: String, japanese: String, english: String) = Question(
        id = id,
        type = QuestionType.VOCABULARY_JA_EN,
        level = 1,
        prompt = japanese,
        choices = listOf("dummy1", english, "dummy2", "dummy3"),
        answerIndex = 1,
        explanation = "",
    )

    private val words = listOf(
        enJa("w1", "agenda", "議題"),
        enJa("w2", "budget", "予算"),
        enJa("w3", "submit", "提出する"),
        enJa("w4", "contract", "契約"),
        enJa("w5", "approve", "承認する"),
        jaEn("w6", "出張", "business trip"),
    )

    @Test
    fun `英→日 の問題から 日→英 を、日→英 の問題から 英→日 を作る`() {
        val all = ReverseVocabulary.withReverses(words)
        val reverse = all.single { it.id == "w1" + ReverseVocabulary.REVERSE_SUFFIX }

        assertEquals(QuestionType.VOCABULARY_JA_EN, reverse.type)
        assertEquals("議題", reverse.prompt)
        assertEquals("agenda", reverse.answer)
        assertEquals("agenda は「議題」", reverse.explanation)

        val fromJaEn = all.single { it.id == "w6" + ReverseVocabulary.REVERSE_SUFFIX }
        assertEquals(QuestionType.VOCABULARY_EN_JA, fromJaEn.type)
        assertEquals("business trip", fromJaEn.prompt)
        assertEquals("出張", fromJaEn.answer)
    }

    @Test
    fun `選択肢はほかの単語から選び、正解と重ならない`() {
        val reverses = ReverseVocabulary.withReverses(words).filter { it.id.endsWith(ReverseVocabulary.REVERSE_SUFFIX) }

        assertEquals(words.size, reverses.size)
        reverses.forEach { q ->
            assertEquals(4, q.choices.toSet().size)
            assertEquals(1, q.choices.count { it == q.answer })
        }
        // 日→英 の選択肢は英語、英→日 の選択肢は日本語
        val english = words.map { it.toEnglish() }.toSet()
        reverses.filter {
            it.type == QuestionType.VOCABULARY_JA_EN
        }.forEach { assertTrue(english.containsAll(it.choices)) }
    }

    @Test
    fun `同じ品詞の単語を選択肢に優先する`() {
        // 「提出する」の逆向きの選択肢には、動詞の approve が入る
        val reverse = ReverseVocabulary.withReverses(words).single { it.id == "w3" + ReverseVocabulary.REVERSE_SUFFIX }

        assertTrue("approve" in reverse.choices)
    }

    @Test
    fun `逆向きの問題がすでにあれば作らない`() {
        val both = listOf(enJa("a", "agenda", "議題"), jaEn("b", "議題", "agenda")) + words.drop(1)

        val all = ReverseVocabulary.withReverses(both)

        assertTrue(all.none { it.id == "a" + ReverseVocabulary.REVERSE_SUFFIX })
        assertTrue(all.none { it.id == "b" + ReverseVocabulary.REVERSE_SUFFIX })
    }

    @Test
    fun `選択肢は毎回同じ（起動のたびに変わらない）`() {
        assertEquals(ReverseVocabulary.withReverses(words), ReverseVocabulary.withReverses(words))
    }

    private fun Question.toEnglish() = if (type == QuestionType.VOCABULARY_EN_JA) prompt else answer

    private val list = listOf(
        Word("acquire", "獲得する、買収する", level = 3, note = "acquire a company（会社を買収する）", similar = listOf("obtain")),
        Word("obtain", "手に入れる", level = 3),
        Word("postpone", "延期する", level = 2),
        Word("estimate", "見積もる", level = 2),
        Word("budget", "予算案", level = 2),
    )

    @Test
    fun `単語リストから 英→日 と 日→英 の問題を作る`() {
        val all = ReverseVocabulary.complete(words, list)

        val enJa = all.single { it.id == "w-acquire" }
        assertEquals(QuestionType.VOCABULARY_EN_JA, enJa.type)
        assertEquals("acquire", enJa.prompt)
        assertEquals("獲得する、買収する", enJa.answer)
        assertEquals(3, enJa.level)
        assertEquals("acquire は「獲得する、買収する」。acquire a company（会社を買収する）", enJa.explanation)

        val jaEn = all.single { it.id == "w-acquire" + ReverseVocabulary.REVERSE_SUFFIX }
        assertEquals("獲得する、買収する", jaEn.prompt)
        assertEquals("acquire", jaEn.answer)
    }

    @Test
    fun `選択肢ごとに、反対側の言葉（英語なら日本語、日本語なら英語）を持つ`() {
        val all = ReverseVocabulary.complete(words, list)
        // budget のように、意味の書き方が2つある単語もあるので、英語と日本語の組で比べる
        val pairs = list.map { it.english to it.japanese } + words.map {
            if (it.type == QuestionType.VOCABULARY_EN_JA) it.prompt to it.answer else it.answer to it.prompt
        }

        val made = all - words.toSet()
        assertTrue(made.isNotEmpty())
        made.forEach { q ->
            assertEquals(q.id, q.choices.size, q.choiceNotes.size)
            assertEquals(q.id, q.prompt, q.choiceNotes[q.answerIndex])
            q.choices.zip(q.choiceNotes).forEach { (choice, note) ->
                val pair = if (q.type == QuestionType.VOCABULARY_JA_EN) choice to note else note to choice
                assertTrue("${q.id}: $pair", pair in pairs)
            }
        }
    }

    @Test
    fun `似た意味の単語は選択肢に出さない`() {
        val all = ReverseVocabulary.complete(words, list)

        // similar に書いた obtain は、acquire の選択肢にも、obtain の選択肢にも出ない
        all.filter { QuestionIds.baseIdOf(it.id) == "w-acquire" }.forEach { q ->
            assertTrue(q.choices.none { it == "obtain" || it == "手に入れる" })
        }
        all.filter { QuestionIds.baseIdOf(it.id) == "w-obtain" }.forEach { q ->
            assertTrue(q.choices.none { it == "acquire" || it == "獲得する、買収する" })
        }
    }

    @Test
    fun `意味に同じ言葉を含む単語は選択肢に出さない`() {
        // budget の「予算」と budget（単語リスト）の「予算案」は重なる
        val all = ReverseVocabulary.complete(words, list)

        val budgetPlan = all.single { it.id == "w-budget" }
        assertTrue(budgetPlan.choices.none { it == "予算" })
    }

    @Test
    fun `単語の id は英語から決まる`() {
        assertEquals("w-business-trip", ReverseVocabulary.idOf(Word("Business trip", "出張", level = 1)))
    }
}
