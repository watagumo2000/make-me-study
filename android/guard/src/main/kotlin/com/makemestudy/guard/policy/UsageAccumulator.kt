package com.makemestudy.guard.policy

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** 保存する使用時間のかたまり */
data class UsageChunk(val packageName: String, val amount: Duration)

/**
 * 使用時間を少しずつためて、まとめて保存するための入れ物。
 *
 * 1秒ごとに DB に書くと家計簿の行が増えすぎるので、次のときにまとめて保存する。
 * - 使っているアプリが変わったとき
 * - たまった時間が [flushThreshold] を超えたとき
 * - たまった時間が残高に届いたとき（残高0になった瞬間にブロックするため）
 */
class UsageAccumulator(private val flushThreshold: Duration = 30.seconds) {
    private var currentPackage: String? = null

    /** ためていて、まだ取り出していない時間 */
    var pending: Duration = Duration.ZERO
        private set

    /**
     * 使用時間を記録する。保存すべきかたまりがあれば返す。
     *
     * @param packageName 時間を消費しているアプリ。消費していなければ null
     * @param balance いま保存されている残高
     */
    fun record(packageName: String?, elapsed: Duration, balance: Duration): List<UsageChunk> {
        val chunks = mutableListOf<UsageChunk>()
        val consuming = packageName?.takeIf { balance > Duration.ZERO }

        if (consuming != currentPackage) {
            flush()?.let(chunks::add)
            currentPackage = consuming
        }
        if (consuming != null) {
            pending += elapsed
            if (pending >= flushThreshold || pending >= balance) {
                flush()?.let(chunks::add)
            }
        }
        return chunks
    }

    /** たまっている分をすべて取り出す（画面が消えたときなど） */
    fun flush(): UsageChunk? {
        val packageName = currentPackage ?: return null
        if (pending == Duration.ZERO) return null
        return UsageChunk(packageName, pending).also { pending = Duration.ZERO }
    }
}
