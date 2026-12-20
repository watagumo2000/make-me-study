package com.makemestudy.core.designsystem.format

import com.makemestudy.core.model.RecoveryTier

/** 回復メニューの種類の呼び方。ホーム画面・ブロック画面・出題画面・家計簿で同じものを使う */
fun RecoveryTier.title(): String = when (this) {
    // 以前のメニュー。家計簿の過去の行にだけ出る
    RecoveryTier.SMALL -> "さっと"
    RecoveryTier.MEDIUM -> "しっかり"
    RecoveryTier.LARGE -> "じっくり"
    RecoveryTier.WORDS, RecoveryTier.WORDS_ENDLESS -> "単語"
    RecoveryTier.GRAMMAR -> "文法"
    RecoveryTier.READING -> "長文"
    RecoveryTier.LISTENING -> "リスニング"
    RecoveryTier.TRANSLATION -> "英訳・和訳"
}

/** 種類の説明（何が出るか） */
fun RecoveryTier.contentDescription(): String = when (this) {
    RecoveryTier.SMALL -> "1問"
    RecoveryTier.MEDIUM -> "5問"
    RecoveryTier.LARGE -> "長文2つ"
    RecoveryTier.WORDS -> "10語"
    RecoveryTier.WORDS_ENDLESS -> "英→日・日→英"
    RecoveryTier.GRAMMAR -> "穴埋め・並べ替え"
    RecoveryTier.READING -> "穴埋め・読解"
    RecoveryTier.LISTENING -> "応答問題・音あり"
    RecoveryTier.TRANSLATION -> "書いて10点満点で採点"
}

/** もらえる時間の目安につける言葉（「1問ごとに 約+3分」） */
fun RecoveryTier.estimateLabel(): String = when (this) {
    RecoveryTier.WORDS, RecoveryTier.WORDS_ENDLESS -> "1語ごとに"
    RecoveryTier.TRANSLATION -> "1文ごとに"
    else -> "1問ごとに"
}
