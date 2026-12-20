package com.makemestudy.core.domain.quiz

/**
 * 復習と新しい問題を混ぜる割合。予定日が来た復習がたまっているほど、復習を多くする。
 *
 * 割合を決まった値にすると、新しい問題を出すペースに復習が追いつかず、復習待ちがたまり続ける
 * （まちがえた問題が予定どおりに出てこないので、いつまでも身につかない）。
 * 逆に、復習をすべて先に出すと、新しい問題がまったく出ない日ができる。
 *
 * @property min 復習の割合の最小（復習待ちが少ないとき）
 * @property max 復習の割合の最大。新しい問題も必ず少しは出す
 * @property fullAt 復習待ちがこの数以上なら [max] にする
 */
data class ReviewMix(val min: Double, val max: Double, val fullAt: Int) {
    init {
        require(min in 0.0..max && max <= 1.0 && fullAt > 0)
    }

    /** 復習待ちが [dueCount] 問のときの、復習の割合 */
    fun share(dueCount: Int): Double = min + (max - min) * minOf(dueCount, fullAt) / fullAt
}
