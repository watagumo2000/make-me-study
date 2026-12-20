package com.makemestudy.core.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.makemestudy.core.model.AnswerRecord
import com.makemestudy.core.model.LedgerEntry
import com.makemestudy.core.model.LedgerEntryType
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.model.TimeAccount
import java.time.Instant
import java.time.LocalDate
import kotlin.time.Duration.Companion.milliseconds

// DB には時間をミリ秒の整数、日付を ISO 形式の文字列で保存する。
// モデル（TimeAccount など）との変換は、このファイルの toEntity / toModel に集める。

/** 口座。常に1行だけ（id = 0） */
@Entity(tableName = "time_account")
data class TimeAccountEntity(
    @PrimaryKey val id: Int = SINGLE_ROW_ID,
    @ColumnInfo(name = "balance_ms") val balanceMs: Long,
    @ColumnInfo(name = "debt_ms") val debtMs: Long,
    @ColumnInfo(name = "logical_day") val logicalDay: String,
    @ColumnInfo(name = "borrowed_today_ms") val borrowedTodayMs: Long,
    @ColumnInfo(name = "daily_grant_claimed") val dailyGrantClaimed: Boolean,
) {
    companion object {
        const val SINGLE_ROW_ID = 0
    }
}

/** 家計簿の1行。追記するだけで、更新も削除もしない */
@Entity(tableName = "ledger_entries", indices = [Index("at_ms")])
data class LedgerEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "at_ms") val atMs: Long,
    val type: String,
    @ColumnInfo(name = "balance_change_ms") val balanceChangeMs: Long,
    @ColumnInfo(name = "debt_change_ms") val debtChangeMs: Long,
    @ColumnInfo(name = "balance_after_ms") val balanceAfterMs: Long,
    @ColumnInfo(name = "debt_after_ms") val debtAfterMs: Long,
    val note: String?,
)

/** 問題に答えた記録 */
@Entity(tableName = "answers", indices = [Index("question_id")])
data class AnswerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "answered_at_ms") val answeredAtMs: Long,
    val correct: Boolean,
    val tier: String,
    /** 問題が出てから答えるまでの時間（ミリ秒）。DB の version 2 で追加したので、それより前の解答は null */
    @ColumnInfo(name = "response_ms") val responseMs: Long? = null,
    /** 英訳・和訳の採点（1〜10点）。DB の version 3 で追加。ほかの問題は null */
    val score: Int? = null,
    /** 正解したが、勘で当たったと申告した。DB の version 4 で追加 */
    @ColumnInfo(defaultValue = "0") val guessed: Boolean = false,
)

fun TimeAccount.toEntity() = TimeAccountEntity(
    balanceMs = balance.inWholeMilliseconds,
    debtMs = debt.inWholeMilliseconds,
    logicalDay = logicalDay.toString(),
    borrowedTodayMs = borrowedToday.inWholeMilliseconds,
    dailyGrantClaimed = dailyGrantClaimed,
)

fun TimeAccountEntity.toModel() = TimeAccount(
    balance = balanceMs.milliseconds,
    debt = debtMs.milliseconds,
    logicalDay = LocalDate.parse(logicalDay),
    borrowedToday = borrowedTodayMs.milliseconds,
    dailyGrantClaimed = dailyGrantClaimed,
)

fun LedgerEntry.toEntity() = LedgerEntryEntity(
    atMs = at.toEpochMilli(),
    type = type.name,
    balanceChangeMs = balanceChange.inWholeMilliseconds,
    debtChangeMs = debtChange.inWholeMilliseconds,
    balanceAfterMs = balanceAfter.inWholeMilliseconds,
    debtAfterMs = debtAfter.inWholeMilliseconds,
    note = note,
)

fun LedgerEntryEntity.toModel() = LedgerEntry(
    at = Instant.ofEpochMilli(atMs),
    type = LedgerEntryType.valueOf(type),
    balanceChange = balanceChangeMs.milliseconds,
    debtChange = debtChangeMs.milliseconds,
    balanceAfter = balanceAfterMs.milliseconds,
    debtAfter = debtAfterMs.milliseconds,
    note = note,
)

fun AnswerRecord.toEntity() = AnswerEntity(
    questionId = questionId,
    answeredAtMs = answeredAt.toEpochMilli(),
    correct = correct,
    tier = tier.name,
    responseMs = responseTime?.inWholeMilliseconds,
    score = score,
    guessed = guessed,
)

fun AnswerEntity.toModel() = AnswerRecord(
    questionId = questionId,
    answeredAt = Instant.ofEpochMilli(answeredAtMs),
    correct = correct,
    tier = RecoveryTier.valueOf(tier),
    responseTime = responseMs?.milliseconds,
    score = score,
    guessed = guessed,
)
