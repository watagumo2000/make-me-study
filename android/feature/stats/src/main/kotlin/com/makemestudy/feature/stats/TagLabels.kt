package com.makemestudy.feature.stats

/** 問題データの分野（tags）の表示名。表にないものは、そのまま表示する */
internal fun tagLabel(tag: String): String = when (tag) {
    "vocabulary" -> "単語"
    "grammar" -> "文法"
    "reading" -> "読解"
    "tense" -> "時制"
    "preposition" -> "前置詞"
    "comparison" -> "比較"
    "relative" -> "関係代名詞"
    "infinitive" -> "不定詞"
    "gerund" -> "動名詞"
    "passive" -> "受け身"
    "conjunction" -> "接続詞"
    "part-of-speech" -> "品詞"
    "agreement" -> "主語と動詞の形"
    "modal" -> "助動詞"
    "word-order" -> "語順"
    "detail" -> "細かい内容の読み取り"
    "main-idea" -> "文書の目的・主題"
    "inference" -> "推測する問題"
    "paraphrase" -> "言いかえ"
    "vocabulary-in-context" -> "文中の単語の意味"
    "intention" -> "発言の意図"
    "not-question" -> "NOT問題（本文にないもの）"
    "sentence-insertion" -> "文を入れる問題"
    "connector" -> "つなぎの言葉（However など）"
    else -> tag
}
