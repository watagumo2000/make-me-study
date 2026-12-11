package com.makemestudy.core.domain.quiz

import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.model.Skill
import kotlin.time.Duration

/** 回復メニューの量ごとの、出題のしかた */
sealed interface QuizFormat {
    /** 単独の問題（短文穴埋め、語順並べ替え）を [count] 問 */
    data class SingleQuestions(val count: Int) : QuizFormat

    /**
     * 単語を [count] 語（暗記向けの予定で出す）。
     * [endless] なら、[count] 語ずつ選んで、やめるまで続ける（目安は1語あたり）
     */
    data class Words(val count: Int, val endless: Boolean = false) : QuizFormat

    /** 英訳・和訳を [count] 問 */
    data class Translations(val count: Int) : QuizFormat

    /** 長文（Part 6 の穴埋め、Part 7 の読解）を本文 [passageCount] 個分。設問はすべて出す */
    data class Passages(val passageCount: Int) : QuizFormat

    /**
     * [pool] の問題からこの出し方で出したとき、全問正解でもらえる時間の目安（平均）。
     * 出せる問題がなければ null。
     */
    fun estimatedPerfectReward(pool: List<Question>, economy: TimeEconomy): Duration? = when (this) {
        is SingleQuestions -> {
            val rewards = pool.filter { it.type.skill == Skill.GRAMMAR }.map(economy::rewardOf)
            if (rewards.isEmpty()) null else economy.perfectRewardFor(List(count) { rewards.average() })
        }

        is Translations -> {
            val rewards = pool.filter { it.type.isTranslation }.map(economy::rewardOf)
            if (rewards.isEmpty()) null else economy.perfectRewardFor(List(count) { rewards.average() })
        }

        is Words -> {
            val rewards = pool.filter { it.type.skill == Skill.VOCABULARY }.map(economy::rewardOf)
            val perSession = if (endless) 1 else count
            if (rewards.isEmpty()) null else economy.perfectRewardFor(List(perSession) { rewards.average() })
        }

        is Passages -> {
            val passages = pool.filter { it.passage != null }.groupBy { it.passage?.id }.values
            if (passages.isEmpty()) {
                null
            } else {
                // 本文1つあたりの設問の数と、設問1つあたりの報酬の平均から見積もる
                val questionsPerPassage = passages.sumOf { it.size } / passages.size
                val rewards = passages.flatten().map(economy::rewardOf)
                economy.perfectRewardFor(List(questionsPerPassage * passageCount) { rewards.average() })
            }
        }
    }

    companion object {
        fun of(tier: RecoveryTier): QuizFormat = when (tier) {
            RecoveryTier.SMALL -> SingleQuestions(count = 1)
            RecoveryTier.MEDIUM -> SingleQuestions(count = 5)
            RecoveryTier.LARGE -> Passages(passageCount = 2)
            RecoveryTier.WORDS -> Words(count = 10)
            RecoveryTier.WORDS_ENDLESS -> Words(count = 10, endless = true)
            RecoveryTier.TRANSLATION -> Translations(count = 3)
        }
    }
}

private fun List<Duration>.average(): Duration = fold(Duration.ZERO) { sum, d -> sum + d } / size
