package com.makemestudy.core.model

/**
 * 問題1問。
 *
 * 4択の問題は [choices] から1つ選ぶ。語順並べ替え（[QuestionType.WORD_ORDER]）は、
 * [choices] に正しい順で語句を持ち、表示するときにシャッフルする（[answerIndex] は使わない）。
 * 英訳・和訳（[QuestionType.isTranslation]）は、[choices] に模範訳を1つだけ持つ（自分で書いて見比べる）。
 *
 * @property level 難しさ。1 = 中3／英検3級、2 = 英検準2級／TOEIC 450、3 = TOEIC 600、4 = TOEIC 730
 * @property prompt 問題文。穴埋めは空欄を "_____" で表す。長文穴埋めは本文中の空欄の印（"[1]" など）
 * @property choices 選択肢。表示するときにシャッフルするので、正解の位置に意味はない
 * @property answerIndex [choices] の中の正解の位置
 * @property explanation 解説（日本語）
 * @property tags 分野（"vocabulary"、"tense"、"preposition" など）。苦手分野の分析に使う
 * @property passage 長文の本文。単独の問題なら null
 * @property alternatives 語順並べ替えの、[choices] の順のほかにも正しい並び（"every morning I drink coffee" など）
 * @property translation 日本語訳。穴埋めなら空欄を埋めた文の訳、読解なら設問の訳。答えたあとに見せる
 * @property choiceNotes 選択肢の意味（[choices] と同じ順。英語なら日本語、日本語なら英語）。答えたあとに見せる。
 *   書いていなければ空、一部だけなら書かないところを "" にする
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
    val alternatives: List<String> = emptyList(),
    val translation: String? = null,
    val choiceNotes: List<String> = emptyList(),
) {
    init {
        if (type.isTranslation) {
            require(choices.size == 1) { "$id: 英訳・和訳の模範訳は1つ" }
        } else {
            require(choices.size >= 2) { "$id: 選択肢は2つ以上" }
        }
        require(answerIndex in choices.indices) { "$id: 正解の位置が選択肢の範囲外" }
        require(choiceNotes.isEmpty() || choiceNotes.size == choices.size) { "$id: 選択肢の意味の数が選択肢とちがう" }
        // 並べ替えは同じ語（the など）が2回出てもよい
        if (type != QuestionType.WORD_ORDER) {
            require(choices.toSet().size == choices.size) { "$id: 選択肢が重複している" }
        }
        require((passage != null) == type.usesPassage) { "$id: 本文があるのは長文の問題だけ" }
    }

    /** 正解。並べ替えなら、正しい順につないだ文 */
    val answer: String
        get() = if (type == QuestionType.WORD_ORDER) choices.joinToString(" ") else choices[answerIndex]
}

/**
 * 問題の種類。
 *
 * @property usesPassage 本文（[Question.passage]）につく設問か
 * @property skill 難易度を調整するときの分野
 */
enum class QuestionType(val skill: Skill, val usesPassage: Boolean = false) {
    /** 英単語 → 日本語の意味 */
    VOCABULARY_EN_JA(Skill.VOCABULARY),

    /** 日本語 → 英単語 */
    VOCABULARY_JA_EN(Skill.VOCABULARY),

    /** 短文の穴埋め（TOEIC Part 5 形式） */
    SENTENCE_COMPLETION(Skill.GRAMMAR),

    /** 語順並べ替え。日本語の意味に合うよう、語句を正しい順に並べる */
    WORD_ORDER(Skill.GRAMMAR),

    /** 長文の穴埋め（TOEIC Part 6 形式）。[Question.passage] の空欄 [Question.prompt] に入るものを選ぶ */
    TEXT_COMPLETION(Skill.READING, usesPassage = true),

    /** 読解（TOEIC Part 7 形式）。[Question.passage] の本文について答える */
    READING_COMPREHENSION(Skill.READING, usesPassage = true),

    /** 和文英訳。日本語の文を英語に訳して書き、模範訳と見比べて自分で採点する */
    TRANSLATION_JA_EN(Skill.TRANSLATION),

    /** 英文和訳。英語の文を日本語に訳して書き、模範訳と見比べて自分で採点する */
    TRANSLATION_EN_JA(Skill.TRANSLATION),

    /** 応答問題（TOEIC Part 2 形式）。質問 [Question.prompt] を聞いて、合う返事を3つから選ぶ。答えるまで文字は見せない */
    LISTENING_RESPONSE(Skill.LISTENING),
    ;

    /** 自分で訳を書く問題（選択肢がなく、自分で採点する） */
    val isTranslation: Boolean get() = skill == Skill.TRANSLATION

    /** 音声を聞いて答える問題 */
    val isListening: Boolean get() = skill == Skill.LISTENING
}
