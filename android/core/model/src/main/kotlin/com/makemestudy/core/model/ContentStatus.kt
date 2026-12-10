package com.makemestudy.core.model

import java.time.Instant

/**
 * 問題データの状態（設定の画面に出す）。
 *
 * @property totalQuestions 今出せる問題の数（同梱 + ダウンロード。長文は設問の数）
 * @property downloadedPacks ダウンロードして使っているパックの数
 * @property lastSyncedAt 最後に更新を確かめられた日時。まだなら null
 * @property lastError 最後の更新でうまくいかなかったこと。うまくいったら null
 * @property skippedPacks ダウンロードしたが、形式がまちがっていて使っていないパック
 * @property syncing 今まさに更新を確かめている
 */
data class ContentStatus(
    val totalQuestions: Int,
    val downloadedPacks: Int,
    val lastSyncedAt: Instant?,
    val lastError: String?,
    val skippedPacks: List<String>,
    val syncing: Boolean,
)

/** 問題データを更新した結果 */
sealed interface ContentSyncResult {
    /**
     * 更新を確かめられた。
     *
     * @property added 新しく入れたパックの数
     * @property updated 中身が変わって入れ直したパックの数
     * @property removed 配信が終わって消したパックの数
     * @property rejected 形式がまちがっていて入れなかったパック（「packId: 理由」）
     */
    data class Success(val added: Int, val updated: Int, val removed: Int, val rejected: List<String>) :
        ContentSyncResult {
        val changed: Boolean get() = added + updated + removed > 0
    }

    /** ネットにつながらないなど、確かめられなかった */
    data class Failure(val message: String) : ContentSyncResult
}
