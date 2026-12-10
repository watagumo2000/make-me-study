package com.makemestudy.core.data.usage

import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 時間の監視サービスが数えたが、まだ DB に保存していない使用時間。
 *
 * 使用時間は30秒ごとにまとめて保存するので、保存された残高だけを表示すると30秒ごとにしか減らない。
 * 画面では「保存された残高 − この値」を表示して、1秒ごとに減って見えるようにする。
 * 監視サービスと画面は同じアプリ（同じプロセス）の中で動くので、メモリ上の値を共有できる。
 */
@Singleton
class UnsavedUsage @Inject constructor() {
    private val current = MutableStateFlow(Duration.ZERO)

    val amount: StateFlow<Duration> = current.asStateFlow()

    fun update(value: Duration) {
        current.value = value.coerceAtLeast(Duration.ZERO)
    }
}
