package com.makemestudy.guard

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import androidx.core.content.getSystemService
import com.makemestudy.guard.policy.AppClassifier
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * 除外アプリとホーム画面のアプリを端末から調べて、[AppClassifier] を作る。
 *
 * フェーズ1は固定の除外リスト。フェーズ2で、地図・決済などをユーザーが設定画面で選べるようにする。
 * 他のアプリの情報を調べるには、AndroidManifest.xml の <queries> に調べたい種類を書いておく必要がある。
 */
class ExcludedAppsResolver @Inject constructor(@param:ApplicationContext private val context: Context) {
    fun resolve(): AppClassifier {
        val launchers = handlersOf(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        val allowed = buildSet {
            addAll(FIXED_ALLOWED_PACKAGES)
            // キーボード
            context.getSystemService<InputMethodManager>()?.inputMethodList?.mapTo(this) { it.packageName }
            // 電話
            context.getSystemService<TelecomManager>()?.defaultDialerPackage?.let(::add)
            addAll(handlersOf(Intent(Intent.ACTION_DIAL)))
            // 設定（何かあったときにサービスを止められるよう、必ず使えるようにしておく）
            addAll(handlersOf(Intent(Settings.ACTION_SETTINGS)))
            // カメラ、時計・アラーム
            addAll(handlersOf(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)))
            addAll(handlersOf(Intent(AlarmClock.ACTION_SHOW_ALARMS)))
        }
        return AppClassifier(
            ownPackage = context.packageName,
            allowedPackages = allowed - launchers,
            launcherPackages = launchers,
        )
    }

    private fun handlersOf(intent: Intent): Set<String> {
        val pm = context.packageManager
        val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return infos.mapTo(mutableSetOf()) { it.activityInfo.packageName }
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
    }
}
