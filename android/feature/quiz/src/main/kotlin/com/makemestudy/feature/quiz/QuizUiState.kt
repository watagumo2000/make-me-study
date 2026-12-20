package com.makemestudy.feature.quiz

import com.makemestudy.core.domain.quiz.PresentedQuestion
import com.makemestudy.core.domain.quiz.TranslationAttempt
import com.makemestudy.core.model.QuestionType
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.model.Skill
import kotlin.time.Duration

sealed interface QuizUiState {
    /** 問題の読み込み中、または報酬の保存中 */
    data object Loading : QuizUiState

    /** 出せる問題がない */
    data object NoQuestions : QuizUiState

    /**
     * 問題に答えているところ。
     *
     * @property questionNumber 何問目か（1から数える）
     * @property reward この問題に正解するともらえる時間（連続正解のボーナスを含む）
     * @property streakBonus 連続正解のボーナスがついている
     * @property selectedIndex 4択で選んだ選択肢。null ならまだ選んでいない
     * @property arrangement 並べ替えで、並べた語句（[PresentedQuestion.choices] の位置）の順
     * @property result 答え合わせの結果。null ならまだ答えていない
     * @property gaveUp 単語・リスニング・英訳・和訳で「わからない」を押した
     * @property guessed 正解した問題を「勘で当たった」と申告した。次へ進むまで取り消せる
     * @property written 英訳・和訳で書いている訳
     * @property revealed 英訳・和訳で、答え合わせして模範訳を見た（このあと10点満点で採点する）
     * @property score 英訳・和訳で選んでいる点（1〜10）。次へ進む（または終わる）まで選び直せる
     * @property endless 「好きなだけ」（[questionCount] は今用意できている数で、出し切ると増える）
     * @property answeredCount この問題を出した時点で答え終わった数
     * @property correctCount ここまでの正解数（この問題を含む）
     * @property replays リスニングで、答える前に聞き直した回数
     * @property maxReplays リスニングで、答える前に聞き直せる回数
     * @property voiceSeed リスニングの声と速さを決める数。聞き直しても同じ声になるよう、問題を出すときに決める
     * @property lastOfPassage 本文の最後の設問（または本文のない問題）
     */
    data class Answering(
        val tier: RecoveryTier,
        val questionNumber: Int,
        val questionCount: Int,
        val question: PresentedQuestion,
        val reward: Duration,
        val selectedIndex: Int? = null,
        val arrangement: List<Int> = emptyList(),
        val result: Boolean? = null,
        val gaveUp: Boolean = false,
        val written: String = "",
        val revealed: Boolean = false,
        val score: Int? = null,
        val correctCount: Int,
        val endless: Boolean = false,
        val answeredCount: Int = questionNumber - 1,
        val streakBonus: Boolean = false,
        val guessed: Boolean = false,
        val lastOfPassage: Boolean = true,
        val replays: Int = 0,
        val maxReplays: Int = 0,
        val voiceSeed: Int = 0,
    ) : QuizUiState {
        /** 発音を聞ける英単語。日本語 → 英語 の問題では、答えがわかってしまうので、答えるまでは null */
        val spokenWord: String?
            get() = when (question.question.type) {
                QuestionType.VOCABULARY_EN_JA -> question.question.prompt
                QuestionType.VOCABULARY_JA_EN -> question.question.answer.takeIf { isAnswered }
                else -> null
            }

        val isListening: Boolean get() = question.question.type.isListening

        /** リスニングで、答える前にもう一度聞ける */
        val canReplay: Boolean get() = isListening && !isAnswered && replays < maxReplays

        /** 見せてよい本文の訳。残りの設問の答えがわかってしまうので、本文の最後の設問に答えるまでは出さない */
        val passageTranslation: String?
            get() = question.question.passage?.translation?.takeIf { isAnswered && lastOfPassage }

        /** 「好きなだけ」で、ここで終わって受け取れる（1問以上答えている） */
        val canStop: Boolean get() = endless && completedCount > 0

        /** 今終わったら受け取れる問題の数（この問題に答えたか、点を選んでいれば含む） */
        val completedCount: Int get() = answeredCount + if (isAnswered || canSubmitScore) 1 else 0

        /** 「わからない」を押せる（単語、リスニングと、模範訳を見る前の英訳・和訳） */
        val canGiveUp: Boolean
            get() = !isAnswered &&
                when (question.question.type.skill) {
                    Skill.VOCABULARY, Skill.LISTENING -> true
                    Skill.TRANSLATION -> !revealed
                    Skill.GRAMMAR, Skill.READING -> false
                }

        /** 「勘で当たった」と申告できる（正解したあと。英訳・和訳は点で表せるので除く） */
        val canReportGuess: Boolean get() = isCorrect && !isTranslation

        val isTranslation: Boolean get() = question.question.type.isTranslation

        /** 英訳・和訳で、答え合わせできる（訳を十分に書いた） */
        val canCheckTranslation: Boolean
            get() = isTranslation &&
                !revealed &&
                !isAnswered &&
                TranslationAttempt.isEnough(written, question.question.answer)

        /** 英訳・和訳で、模範訳を見て採点するところ */
        val canScore: Boolean get() = revealed && !isAnswered

        /** 点を選んだので、次へ進める */
        val canSubmitScore: Boolean get() = canScore && score != null

        val isAnswered: Boolean get() = result != null
        val isCorrect: Boolean get() = result == true
        val isLastQuestion: Boolean get() = !endless && questionNumber == questionCount

        /** 並べ替えで、まだ置いていない語句の位置 */
        val remainingTokens: List<Int> get() = question.choices.indices.filter { it !in arrangement }

        /** 並べ替えで、すべての語句を置いた（答え合わせできる） */
        val canSubmitOrder: Boolean get() = !isAnswered && arrangement.size == question.choices.size
    }

    /**
     * 全問答え終わった。
     *
     * @property earned 回復した時間（返済に回った分も含む）
     * @property repaid そのうち借金の返済に回った時間
     * @property guessedCount 正解のうち、勘で当たったと申告した数
     * @property averageScore 英訳・和訳の採点の平均。採点した文がなければ null
     */
    data class Finished(
        val tier: RecoveryTier,
        val correctCount: Int,
        val questionCount: Int,
        val earned: Duration,
        val repaid: Duration,
        val balanceAfter: Duration,
        val averageScore: Double? = null,
        val guessedCount: Int = 0,
    ) : QuizUiState
}
