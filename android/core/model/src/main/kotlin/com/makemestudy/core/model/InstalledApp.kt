package com.makemestudy.core.model

/** 端末に入っているアプリ（ホーム画面から起動できるもの） */
data class InstalledApp(
    val packageName: String,
    /** 表示名（例：「YouTube」） */
    val label: String,
)
