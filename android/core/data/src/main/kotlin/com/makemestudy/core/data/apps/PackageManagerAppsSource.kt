package com.makemestudy.core.data.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import com.makemestudy.core.model.InstalledApp
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.Collator
import java.util.Locale
import javax.inject.Inject

/**
 * PackageManager から端末のアプリを調べる。
 * 他のアプリの情報を調べるには、AndroidManifest.xml の <queries> に調べたい種類を書いておく必要がある。
 */
internal class PackageManagerAppsSource @Inject constructor(@param:ApplicationContext private val context: Context) :
    InstalledAppsSource {

    private val packageManager: PackageManager get() = context.packageManager

    override fun launchableApps(): List<InstalledApp> {
        val collator = Collator.getInstance(Locale.JAPANESE)
        return handlers(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER))
            .distinctBy { it.activityInfo.packageName }
            .map { info ->
                InstalledApp(
                    packageName = info.activityInfo.packageName,
                    label = info.loadLabel(packageManager).toString(),
                )
            }
            .sortedWith(compareBy(collator) { it.label })
    }

    override fun alwaysAllowedPackages(): Set<String> = buildSet {
        addAll(FIXED_ALLOWED_PACKAGES)
        // キーボード
        context.getSystemService<InputMethodManager>()?.inputMethodList?.mapTo(this) { it.packageName }
        // 電話
        context.getSystemService<TelecomManager>()?.defaultDialerPackage?.let(::add)
        addAll(packagesOf(Intent(Intent.ACTION_DIAL)))
        // 設定（不具合のときに時間の監視を止められるよう、必ず使えるようにしておく）
        addAll(packagesOf(Intent(Settings.ACTION_SETTINGS)))
    }

    override fun suggestedExcludedPackages(): Set<String> = buildSet {
        addAll(packagesOf(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)))
        addAll(packagesOf(Intent(AlarmClock.ACTION_SHOW_ALARMS)))
        addAll(packagesOf(Intent(Intent.ACTION_VIEW, "geo:0,0".toUri())))
        add(GOOGLE_WALLET_PACKAGE)
    }

    override fun launcherPackages(): Set<String> =
        packagesOf(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))

    private fun packagesOf(intent: Intent): Set<String> =
        handlers(intent).mapTo(mutableSetOf()) { it.activityInfo.packageName }

    private fun handlers(intent: Intent): List<ResolveInfo> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, 0)
        }

    private companion object {
        /** どの端末でも除外するシステムのアプリ */
        val FIXED_ALLOWED_PACKAGES = setOf(
            "android", // システムのダイアログ
            "com.android.systemui", // 通知、ステータスバー
            "com.android.settings",
            "com.android.phone", // 通話、緊急通報
            "com.android.server.telecom",
            "com.android.emergency",
            "com.android.permissioncontroller", // 権限の確認ダイアログ
            "com.google.android.permissioncontroller",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.android.intentresolver", // 共有メニュー
        )

        const val GOOGLE_WALLET_PACKAGE = "com.google.android.apps.walletnfcrel"
    }
}
