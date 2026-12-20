package com.makemestudy.core.model

/**
 * 長文問題の本文（Eメール、お知らせ、広告など）。1つの本文に複数の設問がつく（TOEIC Part 6・7 形式）。
 *
 * @property title 文書の種類（例：「Email（Eメール）」）
 * @property text 本文。改行を含む。長文穴埋めなら空欄の印（"[1]" など）を含む
 * @property questionCount この本文についている設問の数（本文を読む時間を設問で分けるのに使う）
 * @property translation 本文の日本語訳。すべての設問に答えたあとに見せる
 */
data class Passage(
    val id: String,
    val level: Int,
    val title: String,
    val text: String,
    val questionCount: Int,
    val translation: String? = null,
)
