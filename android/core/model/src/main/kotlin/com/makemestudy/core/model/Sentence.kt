package com.makemestudy.core.model

/**
 * 英訳・和訳に使う文1つ。問題パックの "sentences" に書く。
 * 英訳（日本語 → 英語）と和訳（英語 → 日本語）の2問をアプリが作る。
 *
 * @property id 文の id。パックをまたいで重ならないようにする（問題の id はこれに向きをつけたもの）
 * @property english 英文（英訳の模範訳）
 * @property japanese 日本語の文（和訳の模範訳）
 * @property level 難しさ（[Question.level] と同じ）
 * @property note 解説（使っている表現、訳すときのポイントなど）
 */
data class Sentence(
    val id: String,
    val english: String,
    val japanese: String,
    val level: Int,
    val note: String? = null,
) {
    init {
        require(id.isNotBlank()) { "文の id が空" }
        require(english.isNotBlank()) { "$id: 英文が空" }
        require(japanese.isNotBlank()) { "$id: 日本語の文が空" }
        require(level in 1..4) { "$id: レベルは1〜4: $level" }
    }
}
