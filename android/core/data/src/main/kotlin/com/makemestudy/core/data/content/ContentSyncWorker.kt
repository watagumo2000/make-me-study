package com.makemestudy.core.data.content

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.makemestudy.core.model.ContentSyncResult
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * 1日1回、問題パックの更新を確かめる。
 * WorkManager は、アプリが閉じていても OS が都合のよいとき（ネットにつながっているときなど）に処理を動かす仕組み。
 * Web でいう Service Worker の定期バックグラウンド同期に近い。
 */
@HiltWorker
class ContentSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: ContentRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = when (repository.sync()) {
        is ContentSyncResult.Success -> Result.success()
        // ネットの不調などは、しばらく待ってやり直す（待つ時間はだんだん長くなる）
        is ContentSyncResult.Failure -> if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
    }

    companion object {
        private const val UNIQUE_NAME = "content-sync"
        private const val MAX_RETRIES = 3

        /** 定期実行を登録する。すでに登録されていれば何もしない（アプリを開くたびに呼んでよい） */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ContentSyncWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
