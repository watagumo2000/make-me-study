package com.makemestudy.core.model

/**
 * 4択問題1問。
 *
 * @property level 難しさ。1 = 中3／英検3級、2 = 英検準2級／TOEIC 450、3 = TOEIC 600、4 = TOEIC 730
 * @property prompt 問題文。穴埋めは空欄を "_____" で表す
 * @property choices 選択肢。表示するときにシャッフルするので、正解の位置に意味はない
 * @property answerIndex [choices] の中の正解の位置
 * @property explanation 解説（日本語）
 * @property tags 分野（"vocabulary"、"tense"、"preposition" など）。苦手分野の分析に使う
 * @property passage 読解問題の本文。単独の問題なら null
 */
data class Question(
    val id: String,
    val type: QuestionType,
    val level: Int,
    val prompt: String,
    val choices: List<String>,
    val answerIndex: Int,
    val explanation: String,
    val tags: List<String> = emptyList(),
    val passage: Passage? = null,
) {
    init {
        require(choices.size >= 2) { "$id: 選択肢は2つ以上" }
        require(answerIndex in choices.indices) { "$id: 正解の位置が選択肢の範囲外" }
        require(choices.toSet().size == choices.size) { "$id: 選択肢が重複している" }
    }

    val answer: String get() = choices[answerIndex]
}

enum class QuestionType {
    /** 英単語 → 日本語の意味 */
    VOCABULARY_EN_JA,

    /** 日本語 → 英単語 */
    VOCABULARY_JA_EN,

    /** 短文の穴埋め（TOEIC Part 5 形式） */
    SENTENCE_COMPLETION,

    /** 読解（TOEIC Part 7 形式）。[Question.passage] の本文について答える */
    READING_COMPREHENSION,
}
