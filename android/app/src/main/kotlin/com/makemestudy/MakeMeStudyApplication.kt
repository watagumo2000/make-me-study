package com.makemestudy

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.makemestudy.core.data.content.ContentSyncWorker
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Hilt の起点。アプリ全体で共有するオブジェクト（DB など）はここを根に作られる。
 * WorkManager の Worker も Hilt で作るよう、ここで WorkManager を準備する（AndroidManifest.xml を参照）。
 */
@HiltAndroidApp
class MakeMeStudyApplication :
    Application(),
    Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        // 1日1回、問題パックの更新を確かめる（登録済みなら何もしない）
        ContentSyncWorker.schedule(this)
    }
}
