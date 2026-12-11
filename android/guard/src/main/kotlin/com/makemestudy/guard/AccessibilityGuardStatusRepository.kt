package com.makemestudy.guard

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.getSystemService
import com.makemestudy.core.data.repository.GuardStatusRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 端末の設定（有効なユーザー補助サービスの一覧）を見て、時間の監視がオンかどうかを知らせる。
 * 設定が変わると ContentObserver で通知が来るので、設定画面から戻ってきたときにすぐ反映される。
 */
internal class AccessibilityGuardStatusRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val usageEvents: UsageEventsSource,
) : GuardStatusRepository {

    override val isGuardEnabled: Flow<Boolean> = callbackFlow {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(isEnabled())
            }
        }
        resolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
            false,
            observer,
        )
        trySend(isEnabled())
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.distinctUntilChanged()

    override val isUsageAccessGranted: Flow<Boolean> = callbackFlow {
        val appOps = context.getSystemService<AppOpsManager>()
        // 許可が変わると通知が来る（設定画面で切り替えて戻ってきたときに、すぐ反映される）
        val listener = AppOpsManager.OnOpChangedListener { _, _ -> trySend(usageEvents.isAccessGranted()) }
        appOps?.startWatchingMode(AppOpsManager.OPSTR_GET_USAGE_STATS, context.packageName, listener)
        trySend(usageEvents.isAccessGranted())
        awaitClose { appOps?.stopWatchingMode(listener) }
    }.distinctUntilChanged()

    private fun isEnabled(): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        val component = ComponentName(context, TimeGuardService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == component }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class GuardModule {
    @Binds
    abstract fun guardStatusRepository(impl: AccessibilityGuardStatusRepository): GuardStatusRepository
}
