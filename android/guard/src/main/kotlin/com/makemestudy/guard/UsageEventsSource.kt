package com.makemestudy.guard

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import androidx.core.content.getSystemService
import com.makemestudy.guard.policy.ForegroundEvent
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject

/**
 * 端末の利用記録（UsageStatsManager）を読む。
 * 読むには「使用状況へのアクセス」の許可が要る（設定アプリでユーザーが許可する特別な権限）。
 */
internal class UsageEventsSource @Inject constructor(@param:ApplicationContext private val context: Context) {

    fun isAccessGranted(): Boolean {
        val appOps = context.getSystemService<AppOpsManager>() ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** [from]〜[to] の出来事。許可がなければ null */
    fun events(from: Instant, to: Instant): List<ForegroundEvent>? {
        if (!isAccessGranted()) return null
        val manager = context.getSystemService<UsageStatsManager>() ?: return null
        val usageEvents = manager.queryEvents(from.toEpochMilli(), to.toEpochMilli()) ?: return null
        val events = mutableListOf<ForegroundEvent>()
        val event = UsageEvents.Event()
        while (usageEvents.hasNextEvent()) {
            usageEvents.getNextEvent(event)
            val type = when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> ForegroundEvent.Type.APP_RESUMED
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED,
                -> ForegroundEvent.Type.APP_PAUSED
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> ForegroundEvent.Type.SCREEN_OFF
                UsageEvents.Event.KEYGUARD_SHOWN -> ForegroundEvent.Type.LOCKED
                UsageEvents.Event.DEVICE_SHUTDOWN -> ForegroundEvent.Type.SHUTDOWN
                else -> null
            } ?: continue
            events += ForegroundEvent(Instant.ofEpochMilli(event.timeStamp), type, event.packageName, event.className)
        }
        return events
    }
}
