package com.makemestudy.core.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
abstract class TimeAccountDao {

    /** 口座を監視する。まだ1度も保存していなければ null */
    @Query("SELECT * FROM time_account WHERE id = ${TimeAccountEntity.SINGLE_ROW_ID}")
    abstract fun observeAccount(): Flow<TimeAccountEntity?>

    @Query("SELECT * FROM time_account WHERE id = ${TimeAccountEntity.SINGLE_ROW_ID}")
    abstract suspend fun getAccount(): TimeAccountEntity?

    @Query("SELECT * FROM ledger_entries ORDER BY id DESC LIMIT :limit")
    abstract fun observeRecentEntries(limit: Int): Flow<List<LedgerEntryEntity>>

    @Query("SELECT * FROM ledger_entries ORDER BY id ASC")
    abstract suspend fun getAllEntries(): List<LedgerEntryEntity>

    /** [sinceMs] 以降の家計簿（統計用） */
    @Query("SELECT * FROM ledger_entries WHERE at_ms >= :sinceMs ORDER BY id ASC")
    abstract fun observeEntriesSince(sinceMs: Long): Flow<List<LedgerEntryEntity>>

    /** 口座の更新と家計簿の追記を、1つのトランザクションでまとめて行う（片方だけ保存されることがない） */
    @Transaction
    open suspend fun save(account: TimeAccountEntity, entries: List<LedgerEntryEntity>) {
        upsertAccount(account)
        if (entries.isNotEmpty()) insertEntries(entries)
    }

    @Upsert
    protected abstract suspend fun upsertAccount(account: TimeAccountEntity)

    @Insert
    protected abstract suspend fun insertEntries(entries: List<LedgerEntryEntity>)
}

@Dao
interface AnswerDao {

    @Insert
    suspend fun insert(answer: AnswerEntity)

    /** 問題ごとに、解いた回数・正解数・最後に解いた日時・最後に正解したかを集計する */
    @Query(
        """
        SELECT
            a.question_id AS questionId,
            COUNT(*) AS attempts,
            SUM(a.correct) AS correctCount,
            MAX(a.answered_at_ms) AS lastAnsweredAtMs,
            (
                SELECT latest.correct FROM answers AS latest
                WHERE latest.question_id = a.question_id
                ORDER BY latest.answered_at_ms DESC, latest.id DESC
                LIMIT 1
            ) AS lastCorrect
        FROM answers AS a
        GROUP BY a.question_id
        """,
    )
    suspend fun getHistory(): List<QuestionHistoryRow>

    /** すべての解答（統計用）。1日に数百件程度なので、まとめて読んでも軽い */
    @Query("SELECT * FROM answers ORDER BY answered_at_ms ASC")
    fun observeAll(): Flow<List<AnswerEntity>>

    /** すべての解答（古い順）。実力値の計算に使う */
    @Query("SELECT * FROM answers ORDER BY answered_at_ms ASC, id ASC")
    suspend fun getAll(): List<AnswerEntity>

    @Query("SELECT COUNT(*) FROM answers WHERE answered_at_ms >= :sinceMs")
    fun observeCountSince(sinceMs: Long): Flow<Int>
}
