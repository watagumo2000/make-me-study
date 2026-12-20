package com.makemestudy.feature.quiz

import com.makemestudy.core.domain.quiz.PresentedQuestion
import kotlin.random.Random

/**
 * 読み上げる台本の1行。
 *
 * @property speaker 話し手の番号（0 から）。番号がちがえば声を変える
 * @property pauseAfterMs 読んだあとの間（ミリ秒）
 */
internal data class SpeechLine(val text: String, val speaker: Int, val pauseAfterMs: Long = 0)

/** 選択肢の記号。リスニングでは、答えるまで文字を見せずに記号だけを出す */
internal fun choiceLetter(index: Int): String = ('A' + index).toString()

/** 応答問題（Part 2）の台本。本番と同じように、質問のあと、別の人が記号と返事を順に読む */
internal fun PresentedQuestion.listeningScript(): List<SpeechLine> =
    listOf(SpeechLine(question.prompt, speaker = 0, pauseAfterMs = 900)) +
        choices.flatMapIndexed { i, choice ->
            listOf(
                SpeechLine("${choiceLetter(i)}.", speaker = 1, pauseAfterMs = 250),
                SpeechLine(choice, speaker = 1, pauseAfterMs = 700),
            )
        }

/** 読む速さ。レベルが上がるほど速くし、問題ごとにも少し変える（同じ速さに慣れてしまわないように） */
internal fun listeningRate(level: Int, seed: Int): Float {
    val base = when {
        level <= 1 -> 0.9f
        level == 2 -> 1.0f
        level == 3 -> 1.07f
        else -> 1.14f
    }
    return base + Random(seed).nextInt(-4, 5) / 100f
}

/** 答えたあとの「ゆっくり聞く」の速さ */
internal const val SLOW_RATE = 0.75f

/** 端末に入っている声1つ。[country] は "US" など */
internal data class VoiceOption(val name: String, val country: String)

/** 話し手ごとに声を選ぶ */
internal object VoiceCasting {
    /** TOEIC に出るアクセントと、選ばれやすさ。ほかの国の声は使わない */
    private val ACCENT_WEIGHTS = mapOf("US" to 3, "GB" to 2, "AU" to 2, "CA" to 2)

    /** 「この言語のふつうの声」を表す名前。ほかの声のどれかと同じ声なので、ほかにあれば使わない */
    private const val DEFAULT_VOICE_SUFFIX = "-language"

    /**
     * [speakers] 人分の声を選ぶ。できるだけちがう声にし、アクセントは話し手ごとに選ぶ。
     * 使える声がなければ空、人数より少なければ同じ声をくり返す
     */
    fun cast(options: List<VoiceOption>, speakers: Int, seed: Int): List<VoiceOption> {
        val random = Random(seed)
        val remaining = options.filter { it.country in ACCENT_WEIGHTS }
            .groupBy { it.country }
            .mapValues { (_, voices) ->
                // 端末が返す順は決まっていないので、同じ seed で同じ声になるよう並べておく
                voices.filterNot { it.name.endsWith(DEFAULT_VOICE_SUFFIX) }.ifEmpty { voices }.sortedBy { it.name }
            }
            .toSortedMap()
        val picked = mutableListOf<VoiceOption>()
        repeat(speakers) {
            val free = remaining.mapValues { (_, voices) -> voices - picked.toSet() }.filterValues { it.isNotEmpty() }
            if (free.isEmpty()) return@repeat
            val tickets = free.keys.flatMap { country -> List(ACCENT_WEIGHTS.getValue(country)) { country } }
            picked += free.getValue(tickets.random(random)).random(random)
        }
        return if (picked.isEmpty()) emptyList() else List(speakers) { picked[it % picked.size] }
    }
}

internal fun accentLabel(country: String): String = when (country) {
    "US" -> "アメリカ"
    "GB" -> "イギリス"
    "AU" -> "オーストラリア"
    "CA" -> "カナダ"
    else -> country
}
