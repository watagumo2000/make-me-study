package com.makemestudy.core.model

/**
 * 読解問題の本文（Eメール、お知らせ、広告など）。1つの本文に複数の設問がつく（TOEIC Part 7 形式）。
 *
 * @property title 文書の種類（例：「Email（Eメール）」）
 * @property text 本文。改行を含む
 */
data class Passage(val id: String, val level: Int, val title: String, val text: String)
