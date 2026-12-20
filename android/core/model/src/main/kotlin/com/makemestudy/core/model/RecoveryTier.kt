package com.makemestudy.core.model

/**
 * 回復メニューで選ぶ「問題の種類」。どれも1問ずつ、やめるまで好きなだけ解ける。
 * もらえる時間は、出た問題ごとに決まる。
 * （名前は DB の解答記録と家計簿に保存しているので変えない・消さない）
 *
 * @property endless 決まった数で終わらず、やめるまで続ける。
 *   false のものは、決まった数を解いていた以前のメニュー（[menu] には出ない。過去の記録を読むために残す）
 * @property needsKeyboard 文字を入力する。ブロック画面（キーボードを出せない）では選べない
 */
enum class RecoveryTier(val endless: Boolean = false, val needsKeyboard: Boolean = false) {
    /** 以前の「さっと」：単独の問題1問 */
    SMALL,

    /** 以前の「しっかり」：単独の問題5問 */
    MEDIUM,

    /** 以前の「じっくり」：長文2つ */
    LARGE,

    /** 以前の「単語」：10語 */
    WORDS,

    /** 単語。ほかの種類とは別に、暗記向けの間隔で出す */
    WORDS_ENDLESS(endless = true),

    /** 文法：短文穴埋め（Part 5）と語順並べ替え */
    GRAMMAR(endless = true),

    /** 長文：Part 6 の長文穴埋めと Part 7 の読解。設問を1問ずつ出し、途中でもやめられる */
    READING(endless = true),

    /** リスニング：Part 2 の応答問題。質問も選択肢も音だけで出す */
    LISTENING(endless = true),

    /** 英訳・和訳。自分で訳を書き、模範訳と見比べて10点満点で採点する */
    TRANSLATION(endless = true, needsKeyboard = true),
    ;

    companion object {
        /** 回復メニューに出す種類（出す順） */
        val menu: List<RecoveryTier> = entries.filter { it.endless }
    }
}
