package com.makemestudy.core.model

/**
 * 単語リストの単語1つ。問題パックの "words" に書く。
 * 4択の問題（英→日・日→英）と選択肢は、アプリがほかの単語から自動で作る。
 *
 * @property japanese 意味。いくつかあれば「、」で並べる（例：「獲得する、買収する」）
 * @property level 難しさ（[Question.level] と同じ）
 * @property note 解説に足す一言（例文、使い方、似た単語とのちがいなど）
 * @property similar 意味が似ている英単語。選択肢に一緒に出すと、どちらも正解に見えてしまうので出さない
 */
data class Word(
    val english: String,
    val japanese: String,
    val level: Int,
    val note: String? = null,
    val similar: List<String> = emptyList(),
) {
    init {
        require(english.isNotBlank()) { "単語の英語が空" }
        require(japanese.isNotBlank()) { "$english: 意味が空" }
        require(level in 1..4) { "$english: レベルは1〜4: $level" }
    }
}
