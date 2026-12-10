package com.makemestudy.guard.policy

/** アプリの分類 */
enum class AppCategory {
    /** このアプリ自身。時間を消費せず、ブロックもしない */
    OWN,

    /** 除外アプリ（電話、設定など）。時間を消費せず、ブロック中でも使える */
    ALLOWED,

    /** ホーム画面。時間は消費しないが、ブロック中はここにもブロック画面を出す（逃げ道をなくす） */
    LAUNCHER,

    /** それ以外のすべてのアプリ。使っている間、時間を消費する */
    TARGET,
}

/**
 * パッケージ名からアプリを分類する。
 * どのパッケージが除外アプリか、どれがホーム画面かは、端末から調べた結果を外から渡す。
 */
class AppClassifier(
    private val ownPackage: String,
    private val allowedPackages: Set<String>,
    private val launcherPackages: Set<String>,
) {
    fun categorize(packageName: String): AppCategory = when (packageName) {
        ownPackage -> AppCategory.OWN
        in allowedPackages -> AppCategory.ALLOWED
        in launcherPackages -> AppCategory.LAUNCHER
        else -> AppCategory.TARGET
    }
}
