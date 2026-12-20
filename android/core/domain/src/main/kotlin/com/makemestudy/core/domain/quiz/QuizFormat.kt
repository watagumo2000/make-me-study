package com.makemestudy.core.domain.quiz

import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.model.Skill
import kotlin.time.Duration

/**
 * 回復メニューの種類ごとの、出題のしかた。
 * 「やめるまで」の種類（[RecoveryTier.endless]）では、ここに書いた数ずつ選び、出し切ったら続きを選ぶ
 * （選ぶたびに、そこまでの解答が実力と復習の予定に反映される）
 */
sealed interface QuizFormat {
    /** 単独の問題（短文穴埋め、語順並べ替え）を [count] 問 */
    data class SingleQuestions(val count: Int) : QuizFormat

    /** 単語を [count] 語（暗記向けの予定で出す） */
    data class Words(val count: Int) : QuizFormat

    /** リスニング（Part 2 の応答問題）を [count] 問 */
    data class Listening(val count: Int) : QuizFormat

    /** 英訳・和訳を [count] 文 */
    data class Translations(val count: Int) : QuizFormat

    /** 長文（Part 6 の穴埋め、Part 7 の読解）を本文 [passageCount] 個分。設問はすべて出す */
    data class Passages(val passageCount: Int) : QuizFormat

    companion object {
        fun of(tier: RecoveryTier): QuizFormat = when (tier) {
            RecoveryTier.SMALL -> SingleQuestions(count = 1)
            RecoveryTier.MEDIUM, RecoveryTier.GRAMMAR -> SingleQuestions(count = 5)
            RecoveryTier.LARGE -> Passages(passageCount = 2)
            RecoveryTier.READING -> Passages(passageCount = 1)
            RecoveryTier.WORDS, RecoveryTier.WORDS_ENDLESS -> Words(count = 10)
            RecoveryTier.LISTENING -> Listening(count = 5)
            RecoveryTier.TRANSLATION -> Translations(count = 3)
        }

        /**
         * [pool] の問題から [tier] で出したとき、1問正解するともらえる時間の目安（平均）。
         * 出せる問題がなければ null。
         */
        fun estimatedRewardPerQuestion(tier: RecoveryTier, pool: List<Question>, economy: TimeEconomy): Duration? {
            val skill = when (of(tier)) {
                is SingleQuestions -> Skill.GRAMMAR
                is Words -> Skill.VOCABULARY
                is Translations -> Skill.TRANSLATION
                is Passages -> Skill.READING
                is Listening -> Skill.LISTENING
            }
            val rewards = pool.filter { it.type.skill == skill }.map(economy::rewardOf)
            return if (rewards.isEmpty()) null else rewards.fold(Duration.ZERO) { sum, d -> sum + d } / rewards.size
        }
    }
}
