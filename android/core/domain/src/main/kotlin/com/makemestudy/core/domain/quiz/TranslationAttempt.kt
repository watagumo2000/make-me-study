package com.makemestudy.core.domain.quiz

/**
 * 英訳・和訳で書いた訳の扱い。
 *
 * 採点は自分でつけるので、ごまかして「できた」を押しても時間は増えないようにしている：
 * 訳を書いて答え合わせすれば、自己採点に関係なく満額もらえる（採点は復習の予定にだけ使う）。
 * そのかわり、ほとんど書かずに答え合わせはできない（[isEnough]）。
 */
object TranslationAttempt {
    /** 模範訳の文字数（空白を除く）に対して、これだけ書けば答え合わせできる */
    const val MIN_LENGTH_PERCENT = 40

    /** [written] が答え合わせできるだけの長さか（模範訳 [model] の文字数の [MIN_LENGTH_PERCENT]% 以上） */
    fun isEnough(written: String, model: String): Boolean =
        written.nonSpaceLength() * 100 >= model.nonSpaceLength() * MIN_LENGTH_PERCENT && written.isNotBlank()

    private fun String.nonSpaceLength(): Int = count { !it.isWhitespace() }
}
