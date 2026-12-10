package com.makemestudy.core.designsystem.format

import java.util.Locale
import kotlin.math.absoluteValue
import kotlin.time.Duration

/**
 * 時間を時計の形式で表す。秒未満は切り捨てる。
 * 例：3分 → "3:00"、1時間5分3秒 → "1:05:03"
 */
fun Duration.toClockText(): String {
    val totalSeconds = inWholeSeconds.absoluteValue
    val hours = totalSeconds / 3600
    val minutes = totalSeconds % 3600 / 60
    val seconds = totalSeconds % 60
    val sign = if (isNegative() && totalSeconds > 0) "-" else ""
    return if (hours > 0) {
        "%s%d:%02d:%02d".format(Locale.ROOT, sign, hours, minutes, seconds)
    } else {
        "%s%d:%02d".format(Locale.ROOT, sign, minutes, seconds)
    }
}

/** 増減を符号付きで表す。例：+3:00、−1:30（マイナスは読みやすい全角幅の記号） */
fun Duration.toSignedClockText(): String = when {
    inWholeSeconds > 0 -> "+" + toClockText()
    inWholeSeconds < 0 -> "−" + (-this).toClockText()
    else -> "±0:00"
}
