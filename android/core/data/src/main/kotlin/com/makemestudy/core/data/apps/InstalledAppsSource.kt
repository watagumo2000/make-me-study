package com.makemestudy.core.data.apps

import com.makemestudy.core.model.InstalledApp

/**
 * 端末に入っているアプリの情報。
 * PackageManager への問い合わせは時間がかかることがあるので、メインスレッド以外から呼ぶこと。
 */
interface InstalledAppsSource {
    /** ホーム画面から起動できるアプリ（表示名の順） */
    fun launchableApps(): List<InstalledApp>

    /** 必ず使えるアプリ（電話、設定、キーボード、システムの画面など）。ユーザーは変更できない */
    fun alwaysAllowedPackages(): Set<String>

    /** 最初から除外しておくおすすめ（カメラ、時計、地図、ウォレット）。ユーザーが変更できる */
    fun suggestedExcludedPackages(): Set<String>

    /** ホーム画面のアプリ */
    fun launcherPackages(): Set<String>
}
