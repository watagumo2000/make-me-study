package com.makemestudy.core.designsystem.format

import com.makemestudy.core.model.RecoveryTier

/** 回復メニューの量の呼び方。ホーム画面・ブロック画面・出題画面で同じものを使う */
fun RecoveryTier.title(): String = when (this) {
    RecoveryTier.SMALL -> "さっと"
    RecoveryTier.MEDIUM -> "しっかり"
    RecoveryTier.LARGE -> "じっくり"
    RecoveryTier.WORDS -> "単語"
}

/** 量の説明（何が出るか） */
fun RecoveryTier.contentDescription(): String = when (this) {
    RecoveryTier.SMALL -> "1問"
    RecoveryTier.MEDIUM -> "5問"
    RecoveryTier.LARGE -> "長文2つ"
    RecoveryTier.WORDS -> "10語"
}
