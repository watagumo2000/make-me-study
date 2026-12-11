package com.makemestudy.core.model

import java.time.Instant
import kotlin.time.Duration

/**
 * 時間の出入りを記録する家計簿の1行。追記するだけで、書き換えない。
 *
 * 銀行の通帳と同じく、変化した量（Change）と変化した後の値（After）の両方を持つ。
 * 最新の行を見れば今の残高がわかり、過去の行を並べれば履歴や統計になる。
 *
 * @property balanceChange 残高の増減（例：問題に正解して +3分）
 * @property debtChange 借金の増減（例：返済で -3分、利子で +1分18秒）
 * @property note 補足（使っていたアプリのパッケージ名、回復の種類など）
 */
data class LedgerEntry(
    val at: Instant,
    val type: LedgerEntryType,
    val balanceChange: Duration,
    val debtChange: Duration,
    val balanceAfter: Duration,
    val debtAfter: Duration,
    val note: String? = null,
)

enum class LedgerEntryType {
    /** 毎朝の無料時間 */
    DAILY_GRANT,

    /** 問題に答えて回復した時間 */
    QUIZ_REWARD,

    /** アプリを使って消費した時間 */
    USAGE,

    /** 緊急借入（残高と借金が同時に増える） */
    LOAN,

    /** 日の区切りでついた利子 */
    INTEREST,

    /**
     * 時間の監視がオフだった間に、対象アプリを使っていた時間（ズル対策）。
     * 監視がオンに戻ったときに、端末の利用記録からあとで計算する。残高で足りない分は借金になる
     */
    UNTRACKED_USAGE,
}
