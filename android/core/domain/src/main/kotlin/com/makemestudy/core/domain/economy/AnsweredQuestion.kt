package com.makemestudy.core.domain.economy

import com.makemestudy.core.model.Question

/** 答えた問題1問と、その結果 */
data class AnsweredQuestion(val question: Question, val correct: Boolean)
