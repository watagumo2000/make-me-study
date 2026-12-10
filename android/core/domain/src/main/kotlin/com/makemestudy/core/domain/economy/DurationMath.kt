package com.makemestudy.core.domain.economy

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * [percent]% 増やして、秒単位に切り上げる（借金の計算用。端数は借りた側の負担にする）。
 * 整数だけで計算するので誤差が出ない。例：780秒 × 110% = 858秒
 */
internal fun Duration.increaseByPercentRoundingUp(percent: Int): Duration {
    require(!isNegative()) { "マイナスの時間には使えない: $this" }
    val increasedMs = ceilDiv(inWholeMilliseconds * (100 + percent), 100L)
    return ceilDiv(increasedMs, 1000L).seconds
}

/**
 * 0以上の整数どうしの割り算で、切り上げる。
 * （Java の Math.ceilDiv は Android 12 にないので自前で書く）
 */
private fun ceilDiv(dividend: Long, divisor: Long): Long = (dividend + divisor - 1) / divisor

/** 秒単位に四捨五入する */
internal fun Duration.roundToWholeSeconds(): Duration = ((inWholeMilliseconds + 500) / 1000 * 1000).milliseconds

/** 10秒単位に四捨五入する（報酬を「3分20秒」のような見やすい値にする） */
internal fun Duration.roundToTenSeconds(): Duration = ((inWholeMilliseconds + 5_000) / 10_000 * 10_000).milliseconds
