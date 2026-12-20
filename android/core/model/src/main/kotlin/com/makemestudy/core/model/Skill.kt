package com.makemestudy.core.model

import kotlin.math.floor

/** 難易度を調整する単位の分野。分野ごとに実力値を持ち、得意な分野だけ先に難しくなる */
enum class Skill {
    /** 単語（英→日、日→英） */
    VOCABULARY,

    /** 文法（Part 5 の短文穴埋め、語順並べ替え） */
    GRAMMAR,

    /** 長文（Part 6 の長文穴埋め、Part 7 の読解） */
    READING,

    /** 英訳・和訳（自分で採点する） */
    TRANSLATION,

    /** リスニング（Part 2 の応答問題） */
    LISTENING,
}

/**
 * 1つの分野の実力。
 *
 * @property rating 実力値。問題のレベル（1〜4）と同じものさしで、2.0 なら「レベル2の問題をおおむね解ける」。
 *   正解すると上がり、まちがえると下がる
 * @property answers この分野で答えた数
 */
data class SkillLevel(val skill: Skill, val rating: Double, val answers: Int) {
    /** 表示するレベル（1〜4） */
    val level: Int get() = floor(rating).toInt().coerceIn(MIN_LEVEL, MAX_LEVEL)

    /** 次のレベルまでの進み具合（0.0〜1.0）。いちばん上のレベルでは 1.0 */
    val progressToNext: Float
        get() = if (rating >= MAX_LEVEL) 1f else (rating - level).toFloat().coerceIn(0f, 1f)

    companion object {
        const val MIN_LEVEL = 1
        const val MAX_LEVEL = 4
    }
}
