package com.makemestudy.core.data.repository

import com.makemestudy.core.domain.economy.AnsweredQuestion
import com.makemestudy.core.domain.economy.BorrowResult
import com.makemestudy.core.domain.economy.Transition
import com.makemestudy.core.model.LedgerEntry
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.model.TimeAccount
import kotlin.time.Duration
import kotlinx.coroutines.flow.Flow

/**
 * 時間の口座の読み書き。画面やサービスは、このインターフェース越しに口座を扱う。
 * どの操作も「今の時刻」で計算し、結果を保存してから返す。
 */
interface TimeAccountRepository {

    /** 口座の最新の状態。保存されるたびに新しい値が流れてくる */
    val account: Flow<TimeAccount>

    /** 家計簿の新しい順 [limit] 件 */
    fun recentEntries(limit: Int): Flow<List<LedgerEntry>>

    /** 日の区切りの処理だけを行う（利子をつける、1日の記録をリセットする） */
    suspend fun settle(): TimeAccount

    suspend fun claimDailyGrant(): Transition

    /** 答えた問題の報酬を受け取る。[tier] は回復メニューで選んだ量（家計簿の補足に書く） */
    suspend fun reward(tier: RecoveryTier, results: List<AnsweredQuestion>): Transition

    suspend fun spend(amount: Duration, packageName: String): Transition

    /** 時間の監視がオフだった間の使用時間を差し引く。残高で足りない分は借金になる */
    suspend fun chargeUntracked(amount: Duration, packageName: String): Transition

    suspend fun borrow(amount: Duration): BorrowResult

    suspend fun borrowableToday(): Duration
}
