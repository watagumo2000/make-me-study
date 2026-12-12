package com.makemestudy.core.domain.quiz

/**
 * 英訳・和訳の10点満点の採点。自分でつけるか、Claude につけてもらった点を入れる。
 * どちらでも同じ基準（[Band]）を使うので、点の意味がずれない。
 */
object TranslationScore {
    const val MIN = 1
    const val MAX = 10

    /** この点以上なら「できた」（正解）とみなす。実力値と正答率の計算に使う */
    const val PASS = 6

    /** 点の目安。[quality] は SM-2 の答えの質（5 = 完ぺき 〜 2 = 覚え直し）で、次に出すまでの間隔を決める */
    enum class Band(val scores: IntRange, val description: String, val quality: Int) {
        PERFECT(9..10, "意味も文法も正しく、自然", quality = 5),
        GOOD(7..8, "意味は正しい。小さなまちがいか、少し不自然なところがある", quality = 4),
        FAIR(6..6, "だいたい伝わるが、直したいところがいくつかある", quality = 3),
        POOR(3..5, "意味が一部ちがう、または大きな文法のまちがいがある", quality = 2),
        BAD(1..2, "ほとんど伝わらない", quality = 2),
    }

    fun bandOf(score: Int): Band = Band.entries.first { score in it.scores }

    fun isPass(score: Int): Boolean = score >= PASS
}
