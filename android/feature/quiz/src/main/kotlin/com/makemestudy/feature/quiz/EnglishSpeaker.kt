package com.makemestudy.feature.quiz

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/** 画面に出ている間だけ使える [EnglishSpeaker]。画面が閉じたら、読み上げ機能との接続を切る */
@Composable
internal fun rememberEnglishSpeaker(): EnglishSpeaker {
    val context = LocalContext.current
    val speaker = remember(context) { EnglishSpeaker(context.applicationContext) }
    DisposableEffect(speaker) { onDispose { speaker.close() } }
    return speaker
}

/**
 * 英語を、端末の読み上げ機能（TextToSpeech）で読む。Web の speechSynthesis に当たる。
 * 音声ファイルを持たずにすみ、英語の音声が端末に入っていればオフラインでも使える。
 */
internal class EnglishSpeaker(context: Context) {
    /** 読み上げられない理由。画面に出す */
    var problem by mutableStateOf<String?>(null)
        private set

    /** 読み上げている途中か */
    var isPlaying by mutableStateOf(false)
        private set

    /** 最後に読んだリスニング問題の、話し手ごとの国（"US" など）。声を選べない端末では空 */
    var accents by mutableStateOf<List<String>>(emptyList())
        private set

    private val mainThread = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    /** 単語1つなら、流れている音楽の音量を下げてもらう */
    private val duckFocus = focusRequest(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)

    /** リスニング問題は聞き取りのじゃまになるので、音楽を止めてもらう（終わると、また流れる） */
    private val pauseFocus = focusRequest(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
    private var heldFocus: AudioFocusRequest? = null

    /** 準備ができる前に頼まれた読み上げ。準備ができたら読む */
    private var waiting: (() -> Unit)? = null
    private var initialized = false
    private var usable = false
    private var closed = false

    private var voices: Map<String, Voice> = emptyMap()

    /** 今読んでいるものの、最後の発話の id。前の読み上げの「終わった」という知らせと区別する */
    private var lastUtteranceId: String? = null
    private var playCount = 0

    // 準備は別のアプリ（読み上げサービス）とつながってから終わるので、結果はあとから onInit に届く
    private val tts: TextToSpeech = TextToSpeech(context) { status -> onInit(status) }

    private fun onInit(status: Int) {
        if (closed) return
        initialized = true
        if (status != TextToSpeech.SUCCESS) {
            problem = "この端末では読み上げ機能を使えません"
            return
        }
        if (tts.setLanguage(Locale.US) < TextToSpeech.LANG_AVAILABLE) {
            problem = "英語の音声が入っていません。端末の設定の「テキスト読み上げ」で、英語の音声を入れてください"
            return
        }
        tts.setAudioAttributes(attributes)
        tts.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) = onFinished(utteranceId)

                override fun onStop(utteranceId: String?, interrupted: Boolean) = onFinished(utteranceId)

                @Deprecated("新しい onError(utteranceId, errorCode) からも呼ばれる")
                override fun onError(utteranceId: String?) = onFinished(utteranceId)
            },
        )
        // 端末に入っていてオフラインで使える英語の声だけを使う（声を選べない端末では null が返ることがある）
        voices = tts.voices.orEmpty()
            .filter { it.locale.language == Locale.ENGLISH.language && !it.isNetworkConnectionRequired }
            .filterNot { TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED in it.features.orEmpty() }
            .associateBy { it.name }
        Log.i(TAG, "使える英語の声: ${voices.values.groupingBy { it.locale.country }.eachCount()}")
        usable = true
        waiting?.invoke()
        waiting = null
    }

    /** 単語などの短い言葉を、アメリカ英語で読む。前のものを読んでいる途中なら、それを止めて読み直す */
    fun speak(text: String) = whenReady {
        begin(duckFocus)
        tts.setLanguage(Locale.US)
        tts.setPitch(1f)
        tts.setSpeechRate(1f)
        enqueue(listOf(SpeechLine(text, speaker = 0))) {}
    }

    /**
     * リスニング問題の台本を読む。話し手ごとに声を変える。
     *
     * @param seed 声と速さを決める数。同じ数なら、聞き直しても同じ声・同じ速さになる
     * @param rate 読む速さ（1.0 がふつう）
     */
    fun play(script: List<SpeechLine>, seed: Int, rate: Float) = whenReady {
        begin(pauseFocus)
        val speakers = script.maxOf { it.speaker } + 1
        val cast = VoiceCasting.cast(voices.values.map { VoiceOption(it.name, it.locale.country) }, speakers, seed)
        accents = cast.map { it.country }
        tts.setLanguage(Locale.US)
        tts.setSpeechRate(rate)
        enqueue(script) { line ->
            val voice = cast.getOrNull(line.speaker)?.let { voices[it.name] }
            if (voice != null) {
                tts.setVoice(voice)
                tts.setPitch(1f)
            } else {
                // 声を選べなければ、高さを変えて別の人に聞こえるようにする
                tts.setPitch(if (line.speaker == 0) 1f else LOW_PITCH)
            }
        }
    }

    private fun whenReady(action: () -> Unit) {
        when {
            closed -> Unit
            !initialized -> waiting = action
            usable -> action()
        }
    }

    private fun begin(focus: AudioFocusRequest) {
        problem = if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) "メディアの音量が0になっています" else null
        releaseFocus()
        audio.requestAudioFocus(focus)
        heldFocus = focus
    }

    private fun enqueue(lines: List<SpeechLine>, prepare: (SpeechLine) -> Unit) {
        playCount++
        // 前のものを止めて、待ち行列を空にする
        tts.stop()
        lastUtteranceId = "$playCount-${lines.lastIndex}"
        isPlaying = true
        lines.forEachIndexed { i, line ->
            prepare(line)
            val spoken = tts.speak(line.text, TextToSpeech.QUEUE_ADD, null, "$playCount-$i")
            if (spoken != TextToSpeech.SUCCESS) {
                tts.stop()
                finish()
                problem = "読み上げられませんでした。もう一度押してください"
                return
            }
            if (i < lines.lastIndex && line.pauseAfterMs > 0) {
                tts.playSilentUtterance(line.pauseAfterMs, TextToSpeech.QUEUE_ADD, "$playCount-$i-pause")
            }
        }
    }

    /** 読み上げサービスの側のスレッドから呼ばれるので、画面のスレッドに移してから処理する */
    private fun onFinished(utteranceId: String?) {
        mainThread.post { if (utteranceId == lastUtteranceId) finish() }
    }

    private fun finish() {
        lastUtteranceId = null
        isPlaying = false
        releaseFocus()
    }

    fun stop() {
        waiting = null
        if (!usable) return
        tts.stop()
        finish()
        // 音量などの一時的な注意は、次の問題に残さない
        problem = null
    }

    fun close() {
        stop()
        closed = true
        tts.shutdown()
    }

    private fun releaseFocus() {
        heldFocus?.let(audio::abandonAudioFocusRequest)
        heldFocus = null
    }

    private fun focusRequest(gain: Int) = AudioFocusRequest.Builder(gain).setAudioAttributes(attributes).build()

    private companion object {
        const val TAG = "EnglishSpeaker"
        const val LOW_PITCH = 0.8f
    }
}
