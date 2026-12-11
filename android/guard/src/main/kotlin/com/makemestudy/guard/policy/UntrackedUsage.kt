package com.makemestudy.guard.policy

import java.time.Instant
import kotlin.time.Duration
import kotlin.time.toKotlinDuration

/** 端末の利用記録（UsageStatsManager）のうち、使用時間の計算に使う出来事 */
data class ForegroundEvent(
    val at: Instant,
    val type: Type,
    val packageName: String? = null,
    val className: String? = null,
) {
    enum class Type {
        /** アプリの画面が前に出た */
        APP_RESUMED,

        /** アプリの画面が隠れた */
        APP_PAUSED,

        /** 画面が消えた */
        SCREEN_OFF,

        /** ロック画面が出た */
        LOCKED,

        /** 電源が切れた */
        SHUTDOWN,
    }
}

/**
 * 時間の監視がオフだった間（[from]〜[to]）に、対象アプリを使っていた時間を、端末の利用記録から計算する（ズル対策）。
 *
 * 利用記録には「アプリの画面が前に出た・隠れた」「画面が消えた」などの出来事が時刻つきで残っている。
 * これを古い順にたどり、対象アプリ（[AppCategory.TARGET]）が前に出ていた区間を足し合わせる。
 *
 * - [events] は [from] より前から渡す（監視がオフになった瞬間にすでに使っていたアプリを知るため）。
 *   区間は [from]〜[to] の中だけを数える
 * - 画面が消えた・ロック画面が出た・電源が切れたら、そこで区切る
 * - 同じアプリの中で画面が切り替わっても、続けて使っていたとみなす
 */
object UntrackedUsage {
    fun calculate(
        events: List<ForegroundEvent>,
        from: Instant,
        to: Instant,
        classifier: AppClassifier,
    ): Map<String, Duration> {
        if (!from.isBefore(to)) return emptyMap()
        val usage = mutableMapOf<String, Duration>()
        var current: ForegroundEvent? = null

        fun close(end: Instant) {
            val started = current ?: return
            current = null
            val packageName = started.packageName ?: return
            if (classifier.categorize(packageName) != AppCategory.TARGET) return
            val start = maxOf(started.at, from)
            val stop = minOf(end, to)
            if (!start.isBefore(stop)) return
            val length = java.time.Duration.between(start, stop).toKotlinDuration()
            usage[packageName] = (usage[packageName] ?: Duration.ZERO) + length
        }

        for (event in events.sortedBy { it.at }) {
            if (!event.at.isBefore(to)) break
            when (event.type) {
                ForegroundEvent.Type.APP_RESUMED -> {
                    // 同じアプリの中の画面の切り替えなら、続けて使っているので区切らない
                    if (current?.packageName != event.packageName) {
                        close(event.at)
                        current = event
                    } else {
                        current = current?.copy(className = event.className)
                    }
                }

                ForegroundEvent.Type.APP_PAUSED -> {
                    val now = current
                    if (now != null && now.packageName == event.packageName && now.className == event.className) {
                        close(event.at)
                    }
                }

                ForegroundEvent.Type.SCREEN_OFF,
                ForegroundEvent.Type.LOCKED,
                ForegroundEvent.Type.SHUTDOWN,
                -> close(event.at)
            }
        }
        close(to)
        return usage
    }
}
