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
 * これを古い順にたどり、画面に出ている（RESUMED の）アプリの画面を覚えておく。
 *
 * - 小窓（ポップアップ表示・ピクチャー・イン・ピクチャー）では、操作中のアプリと一緒に複数の画面が同時に出ている。
 *   監視中と同じく（[GuardPolicy.consumingPackage]）、対象アプリが1つでも見えていれば時間を数える。
 *   同時に2つ見えていても2倍にはせず、あとから前に出た方のアプリの時間にする
 * - [events] は [from] より前から渡す（監視がオフになった瞬間にすでに見えていたアプリを知るため）。
 *   区間は [from]〜[to] の中だけを数える
 * - 画面が消えた・ロック画面が出た・電源が切れたら、すべての画面が隠れたとみなす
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
        // 見えている画面（アプリ, 画面の名前）。後から前に出たものほど後ろ（LinkedHashMap は入れた順を覚える）
        val visible = LinkedHashMap<Pair<String, String?>, Unit>()
        var last = from

        /** 前の出来事から [until] までの時間を、そのとき見えていた対象アプリにつける */
        fun count(until: Instant) {
            val start = maxOf(last, from)
            val end = minOf(until, to)
            if (start.isBefore(end)) {
                val target = visible.keys.lastOrNull { classifier.categorize(it.first) == AppCategory.TARGET }?.first
                if (target != null) {
                    val length = java.time.Duration.between(start, end).toKotlinDuration()
                    usage[target] = (usage[target] ?: Duration.ZERO) + length
                }
            }
            if (until.isAfter(last)) last = until
        }

        for (event in events.sortedBy { it.at }) {
            if (!event.at.isBefore(to)) break
            count(event.at)
            val packageName = event.packageName
            when (event.type) {
                ForegroundEvent.Type.APP_RESUMED -> if (packageName != null) {
                    val key = packageName to event.className
                    visible.remove(key)
                    visible[key] = Unit
                }

                ForegroundEvent.Type.APP_PAUSED -> if (packageName != null) {
                    visible.remove(packageName to event.className)
                }

                ForegroundEvent.Type.SCREEN_OFF,
                ForegroundEvent.Type.LOCKED,
                ForegroundEvent.Type.SHUTDOWN,
                -> visible.clear()
            }
        }
        count(to)
        return usage
    }
}
