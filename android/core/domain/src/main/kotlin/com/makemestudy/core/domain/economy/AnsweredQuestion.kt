package com.makemestudy.core.domain.economy

import com.makemestudy.core.model.Question

/**
 * 答えた問題1問と、その結果。
 *
 * @property replays リスニングで、答える前に聞き直した回数
 */
data class AnsweredQuestion(val question: Question, val correct: Boolean, val replays: Int = 0)
