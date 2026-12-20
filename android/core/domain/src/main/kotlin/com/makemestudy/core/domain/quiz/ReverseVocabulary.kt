package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
import com.makemestudy.core.model.Word
import kotlin.random.Random

/**
 * 単語カードを作る。
 *
 * - 単語リスト（[Word]：英語・意味・レベルだけ）から、英→日 の問題を作る
 * - すべての単語の問題から、逆向きの問題を作る（英→日 の問題から 日→英 を、日→英 の問題から 英→日 を）。
 *   単語カードの表と裏の両方を覚えられるようにするため。問題データに書くのは片方だけでよい
 *
 * 逆向きの問題は id が別（[REVERSE_SUFFIX] つき）なので、出題の予定（[VocabularySchedule]）も別々に進む。
 * 選択肢（正解以外の3つ）は、ほかの単語から選ぶ（[pickDistractors]）。
 */
object ReverseVocabulary {
    /** 逆向きの問題の id につける（[QuestionIds]） */
    const val REVERSE_SUFFIX = "~rev"

    /** 単語リストから作った問題の id の頭につける（例：acquire → "w-acquire"） */
    const val WORD_ID_PREFIX = "w-"

    private const val DISTRACTOR_COUNT = 3

    /** レベルは1〜4なので、差は最大3 */
    private const val MAX_LEVEL_DISTANCE = 3

    /** 単語リストの単語の問題の id。英語から決まるので、どのパックに書いても同じ単語は同じ id になる */
    fun idOf(word: Word): String = WORD_ID_PREFIX + word.english.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

    /** [questions] に、単語の逆向きの問題を足したもの */
    fun withReverses(questions: List<Question>): List<Question> = complete(questions, emptyList())

    /**
     * [questions] に、単語リスト [words] から作った問題と、すべての単語の逆向きの問題を足したもの。
     * 選択肢は、[questions] の単語と [words] の両方から選ぶ。
     */
    fun complete(questions: List<Question>, words: List<Word>): List<Question> {
        val written = questions.filter { it.type.isVocabulary }
        val pool = Pool(written.map { it.toPair() } + words.map { it.toPair() })

        val fromWords = words.mapNotNull { word ->
            val id = idOf(word)
            val distractors = pickDistractors(word.toPair(), pool, toEnglish = false, seed = id)
                ?: return@mapNotNull null
            Question(
                id = id,
                type = QuestionType.VOCABULARY_EN_JA,
                level = word.level,
                prompt = word.english,
                choices = listOf(word.japanese) + distractors.map { it.japanese },
                answerIndex = 0,
                explanation = word.explanation(),
                tags = listOf("vocabulary"),
                choiceNotes = listOf(word.english) + distractors.map { it.english },
            )
        }

        val cards = written + fromWords
        val existing = cards.map { it.type to it.prompt.normalized() }.toSet()
        val similarByEnglish = words.associate { it.english.normalized() to it.toPair().similar }
        val reverses = cards.mapNotNull { question ->
            val reverseType = question.type.reversed()
            val toEnglish = reverseType == QuestionType.VOCABULARY_JA_EN
            val base = question.toPair()
            val pair = base.copy(similar = base.similar + similarByEnglish[base.english.normalized()].orEmpty())
            val reversePrompt = if (toEnglish) pair.japanese else pair.english
            if ((reverseType to reversePrompt.normalized()) in existing) return@mapNotNull null
            val id = question.id + REVERSE_SUFFIX
            val distractors = pickDistractors(pair, pool, toEnglish, seed = id) ?: return@mapNotNull null
            Question(
                id = id,
                type = reverseType,
                level = question.level,
                prompt = reversePrompt,
                choices = (listOf(pair) + distractors).map { if (toEnglish) it.english else it.japanese },
                answerIndex = 0,
                explanation = question.explanation,
                tags = question.tags,
                choiceNotes = (listOf(pair) + distractors).map { if (toEnglish) it.japanese else it.english },
            )
        }
        return questions + fromWords + reverses
    }

    /** 単語1つの 英語と日本語の組。[similar] は意味が似ている英単語（小文字） */
    private data class Pair(
        val english: String,
        val japanese: String,
        val level: Int,
        val similar: Set<String> = emptySet(),
    ) {
        // 選択肢を選ぶたびに何度も使うので、作ったときに1回だけ計算しておく
        val partOfSpeech: PartOfSpeech = PartOfSpeech.of(english, japanese)
        val meanings: List<String> = meaningsOf(japanese)
    }

    /**
     * 選択肢（正解以外）を [pool] から選ぶ。足りなければ null。
     *
     * - 同じ品詞（[PartOfSpeech.of] で見分ける）、近いレベルの単語を優先する
     *   （品詞がちがうと、見ただけで答えがわかるため）
     * - 正解と意味が重なる単語（似た意味の語として [Word.similar] に書いたもの、意味に同じ言葉を含むもの）は選ばない
     *   （どちらも正解に見えてしまうため）
     * - 選び方は [seed]（問題の id）から決まる（起動のたびに選択肢が変わらない）
     */
    private fun pickDistractors(pair: Pair, pool: Pool, toEnglish: Boolean, seed: String): List<Pair>? {
        fun Pair.answerSide() = if (toEnglish) english else japanese
        val random = Random(seed.hashCode())
        val chosen = mutableListOf<Pair>()
        val chosenKeys = mutableSetOf<String>()
        // 同じ品詞 → ほかの品詞 の順に、レベルの差が小さいグループから、ランダムな順で見ていく
        val partsOfSpeech = listOf(pair.partOfSpeech) + PartOfSpeech.entries.filter { it != pair.partOfSpeech }
        for (partOfSpeech in partsOfSpeech) {
            for (distance in 0..MAX_LEVEL_DISTANCE) {
                val levels = setOf(pair.level - distance, pair.level + distance)
                val group = levels.flatMap { pool.group(partOfSpeech, it) }.shuffled(random)
                for (candidate in group) {
                    val key = candidate.answerSide().normalized()
                    if (key in chosenKeys || !candidate.isDistinctFrom(pair)) continue
                    chosen += candidate
                    chosenKeys += key
                    if (chosen.size == DISTRACTOR_COUNT) return chosen
                }
            }
        }
        return null
    }

    /**
     * 選択肢の候補。品詞とレベルでグループに分けておく。
     * 単語が数千あっても、1問ごとに全部を見比べずにすむ（近いグループから見ていけばよい）
     */
    private class Pool(pairs: List<Pair>) {
        private val groups = pairs.groupBy { it.partOfSpeech to it.level }

        fun group(partOfSpeech: PartOfSpeech, level: Int): List<Pair> = groups[partOfSpeech to level].orEmpty()
    }

    private fun Pair.isDistinctFrom(answer: Pair): Boolean {
        val english = english.normalized()
        val answerEnglish = answer.english.normalized()
        if (english == answerEnglish || japanese == answer.japanese) return false
        if (english in answer.similar || answerEnglish in similar) return false
        // 「予定」と「予定表」のように、意味の言葉が重なるものは選ばない
        return meanings.none { mine -> answer.meanings.any { theirs -> mine in theirs || theirs in mine } }
    }

    /** 「（会議の）議題、予定表」→ ["議題", "予定表"]（かっこの補足を除き、「、」で分ける。1文字の言葉は比べない） */
    private fun meaningsOf(japanese: String): List<String> = japanese
        .replace(PARENTHESES, "")
        .split('、', '，', ',', '／', '/')
        .map { it.trim().removeSuffix("する").removeSuffix("な").removeSuffix("の") }
        .filter { it.length >= 2 }

    private val PARENTHESES = Regex("（[^）]*）|\\([^)]*\\)")

    private enum class PartOfSpeech {
        VERB,
        ADJECTIVE,
        ADVERB,
        NOUN,
        ;

        companion object {
            /**
             * 品詞をおおまかに見分ける。
             * 1. 日本語の意味がはっきりした終わり方（「〜する」「〜な」「〜に」）なら、それで決める
             * 2. 英語の語尾（-ly、-tion、-ous など）で決める
             * 3. 日本語の意味の終わり方（「〜る」「〜い」など）で決める
             */
            fun of(english: String, japanese: String): PartOfSpeech {
                // 「（値段が）手ごろな」のような補足のかっこを除き、「、」で並べた最初の意味で見る
                val word = japanese.replace(PARENTHESES, "").substringBefore('、').trim()
                val en = english.trim().lowercase()
                return when {
                    word.endsWith("する") -> VERB
                    word.endsWith("な") -> ADJECTIVE
                    word.endsWith("に") || word.endsWith("と") -> ADVERB
                    ' ' !in en && en.length > 4 && en.endsWith("ly") && !en.endsWith("ply") -> ADVERB
                    NOUN_SUFFIXES.any { en.endsWith(it) } -> NOUN
                    ADJECTIVE_SUFFIXES.any { en.endsWith(it) } -> ADJECTIVE
                    // qualified、experienced など（need、exceed のような -eed の動詞は除く）
                    ' ' !in en && en.endsWith("ed") && !en.endsWith("eed") -> ADJECTIVE
                    VERB_ENDINGS.any { word.endsWith(it) } -> VERB
                    word.endsWith("い") || word.endsWith("の") || word.endsWith("た") -> ADJECTIVE
                    else -> NOUN
                }
            }

            private val VERB_ENDINGS = listOf("る", "う", "す", "く", "ぐ", "む", "ぶ", "つ", "ぬ")
            private val NOUN_SUFFIXES = listOf("tion", "sion", "ment", "ness", "ity", "ance", "ence", "ship")
            private val ADJECTIVE_SUFFIXES = listOf("ous", "ful", "ible", "able", "less")
        }
    }

    private fun Word.toPair() = Pair(english, japanese, level, similar.map { it.normalized() }.toSet())

    private fun Word.explanation(): String = "$english は「$japanese」。" + note.orEmpty()

    private fun Question.toPair(): Pair = when (type) {
        QuestionType.VOCABULARY_EN_JA -> Pair(english = prompt, japanese = answer, level = level)
        else -> Pair(english = answer, japanese = prompt, level = level)
    }

    private val QuestionType.isVocabulary: Boolean
        get() = this == QuestionType.VOCABULARY_EN_JA || this == QuestionType.VOCABULARY_JA_EN

    private fun QuestionType.reversed(): QuestionType =
        if (this == QuestionType.VOCABULARY_EN_JA) QuestionType.VOCABULARY_JA_EN else QuestionType.VOCABULARY_EN_JA

    private fun String.normalized(): String = trim().lowercase()
}
