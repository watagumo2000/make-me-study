package com.makemestudy.core.model

/**
 * 回復メニューで選ぶ「量」。もらえる時間は量ではなく、出た問題ごとに決まる。
 * （名前は DB の解答記録に保存しているので変えない）
 */
enum class RecoveryTier {
    /** さっと：1問 */
    SMALL,

    /** しっかり：5問 */
    MEDIUM,

    /** じっくり：長文2つ */
    LARGE,
}
