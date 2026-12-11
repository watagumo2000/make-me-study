package com.makemestudy.core.domain.stats

import com.makemestudy.core.model.LedgerEntry
import com.makemestudy.core.model.LedgerEntryType
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.toJavaDuration

/**
 * 履歴の1行。使用時間は続けて使った分をまとめて1行にする。
 *
 * @property entry 表示する内容。まとめた行は、増減を合計し、残高・借金はいちばん新しい行のもの
 * @property startedAt 使用の行だけ：使い始めた時刻（[LedgerEntry.at] は使い終わった時刻）
 */
data class LedgerHistoryItem(val entry: LedgerEntry, val startedAt: Instant? = null)

/**
 * 家計簿を、画面に出す履歴にする。
 *
 * 使用時間は、アプリが落ちても失われないよう30秒ごとに保存しているので、そのまま並べると30秒ごとに行が出る。
 * そこで、同じアプリを続けて使った分（あいだに別の行がなく、すき間が [maxGap] 以内）を1行にまとめる。
 * 家計簿そのもの（DB）は書き換えない。表示するときだけまとめる。
 */
object LedgerHistory {
    val DEFAULT_MAX_GAP: Duration = 5.minutes

    /** [entries] は新しい順。返す履歴も新しい順 */
    fun group(entries: List<LedgerEntry>, maxGap: Duration = DEFAULT_MAX_GAP): List<LedgerHistoryItem> {
        val items = mutableListOf<LedgerHistoryItem>()
        // 古い順にたどって、直前の行につなげられるか見る
        for (entry in entries.asReversed()) {
            val last = items.lastOrNull()
            if (entry.type != LedgerEntryType.USAGE) {
                items += LedgerHistoryItem(entry)
                continue
            }
            val startedAt = entry.at.minus((-entry.balanceChange).toJavaDuration())
            if (last != null && last.canContinueWith(entry, startedAt, maxGap)) {
                items[items.lastIndex] = last.copy(
                    entry = entry.copy(
                        balanceChange = last.entry.balanceChange + entry.balanceChange,
                        debtChange = last.entry.debtChange + entry.debtChange,
                    ),
                )
            } else {
                items += LedgerHistoryItem(entry, startedAt)
            }
        }
        return items.asReversed()
    }

    private fun LedgerHistoryItem.canContinueWith(next: LedgerEntry, nextStartedAt: Instant, maxGap: Duration) =
        entry.type == LedgerEntryType.USAGE &&
            entry.note == next.note &&
            !nextStartedAt.isAfter(entry.at.plus(maxGap.toJavaDuration()))
}
