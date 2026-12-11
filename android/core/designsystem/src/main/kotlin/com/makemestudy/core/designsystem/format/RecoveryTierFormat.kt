package com.makemestudy.core.designsystem.format

import com.makemestudy.core.model.RecoveryTier

/** 回復メニューの量の呼び方。ホーム画面・ブロック画面・出題画面で同じものを使う */
fun RecoveryTier.title(): String = when (this) {
    RecoveryTier.SMALL -> "さっと"
    RecoveryTier.MEDIUM -> "しっかり"
    RecoveryTier.LARGE -> "じっくり"
    RecoveryTier.WORDS -> "単語"
    RecoveryTier.WORDS_ENDLESS -> "単語・好きなだけ"
}

/** 量の説明（何が出るか） */
fun RecoveryTier.contentDescription(): String = when (this) {
    RecoveryTier.SMALL -> "1問"
    RecoveryTier.MEDIUM -> "5問"
    RecoveryTier.LARGE -> "長文2つ"
    RecoveryTier.WORDS -> "10語"
    RecoveryTier.WORDS_ENDLESS -> "やめるまで"
}

/** もらえる時間の目安につける言葉（「全問正解で 約+18分」「1語ごとに 約+2分」） */
fun RecoveryTier.estimateLabel(): String = if (endless) "1語ごとに" else "全問正解で"
