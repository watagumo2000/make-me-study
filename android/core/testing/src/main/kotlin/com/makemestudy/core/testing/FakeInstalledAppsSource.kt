package com.makemestudy.core.testing

import com.makemestudy.core.data.apps.InstalledAppsSource
import com.makemestudy.core.model.InstalledApp

class FakeInstalledAppsSource(
    var apps: List<InstalledApp> = listOf(
        InstalledApp("com.example.camera", "カメラ"),
        InstalledApp("com.example.maps", "地図"),
        InstalledApp("com.example.settings", "設定"),
        InstalledApp("com.example.sns", "SNS"),
        InstalledApp("com.example.video", "動画"),
    ),
    var alwaysAllowed: Set<String> = setOf("com.example.settings"),
    var suggested: Set<String> = setOf("com.example.camera", "com.example.maps"),
    var launchers: Set<String> = setOf("com.example.launcher"),
) : InstalledAppsSource {
    override fun launchableApps(): List<InstalledApp> = apps

    override fun alwaysAllowedPackages(): Set<String> = alwaysAllowed

    override fun suggestedExcludedPackages(): Set<String> = suggested

    override fun launcherPackages(): Set<String> = launchers
}
