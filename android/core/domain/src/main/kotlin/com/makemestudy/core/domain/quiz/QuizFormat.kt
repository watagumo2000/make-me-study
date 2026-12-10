package com.makemestudy.core.domain.quiz

import com.makemestudy.core.model.RecoveryTier

/** 回復の種類ごとの、出題のしかた */
sealed interface QuizFormat {
    /** 単独の問題（単語、短文穴埋め）を [count] 問 */
    data class SingleQuestions(val count: Int) : QuizFormat

    /** 読解問題（本文と、その設問すべて）を本文 [passageCount] 個分 */
    data class ReadingPassages(val passageCount: Int) : QuizFormat

    companion object {
        fun of(tier: RecoveryTier): QuizFormat = when (tier) {
            RecoveryTier.SMALL -> SingleQuestions(count = 1)
            RecoveryTier.MEDIUM -> SingleQuestions(count = 5)
            // 本文1つに設問3つで、約5〜10分
            RecoveryTier.LARGE -> ReadingPassages(passageCount = 2)
        }
    }
}
