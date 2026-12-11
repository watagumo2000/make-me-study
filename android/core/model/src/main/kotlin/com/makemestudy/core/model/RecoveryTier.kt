package com.makemestudy.core.model

/**
 * 回復メニューで選ぶ「量」。もらえる時間は量ではなく、出た問題ごとに決まる。
 * （名前は DB の解答記録に保存しているので変えない）
 *
 * @property endless 決まった数で終わらず、やめるまで続ける
 * @property needsKeyboard 文字を入力する。ブロック画面（キーボードを出せない）では選べない
 */
enum class RecoveryTier(val endless: Boolean = false, val needsKeyboard: Boolean = false) {
    /** さっと：1問 */
    SMALL,

    /** しっかり：5問 */
    MEDIUM,

    /** じっくり：長文2つ */
    LARGE,

    /** 単語：10語。ほかの量には単語を出さず、暗記向けの間隔（[Question] の単語だけの予定）で出す */
    WORDS,

    /** 単語・好きなだけ：やめるまで単語を出し続ける。やめたときに、答えた分の時間をもらう */
    WORDS_ENDLESS(endless = true),

    /** 英訳・和訳：3文。自分で訳を書き、模範訳と見比べて自分で採点する */
    TRANSLATION(needsKeyboard = true),
}
