package com.makemestudy.core.model

/** ブロック画面で選べる回復の種類 */
enum class RecoveryTier {
    /** すぐ解ける1問（約10〜20秒） */
    SMALL,

    /** そこそこ時間のかかるセット（約2〜3分） */
    MEDIUM,

    /** 重い問題（約5〜10分） */
    LARGE,
}
