package com.makemestudy.feature.quiz

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/** 画面に出ている間だけ使える [WordSpeaker]。画面が閉じたら、読み上げ機能との接続を切る */
@Composable
internal fun rememberWordSpeaker(): WordSpeaker {
    val context = LocalContext.current
    val speaker = remember(context) { WordSpeaker(context.applicationContext) }
    DisposableEffect(speaker) { onDispose { speaker.close() } }
    return speaker
}

/**
 * 英語を、端末の読み上げ機能（TextToSpeech）で読む。Web の speechSynthesis に当たる。
 * 音声ファイルを持たずにすみ、英語の音声が端末に入っていればオフラインでも使える。
 */
internal class WordSpeaker(context: Context) {
    /** 読み上げられない理由。画面に出す */
    var problem by mutableStateOf<String?>(null)
        private set

    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    /** 読んでいる間だけ、流れている音楽の音量を下げてもらう */
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .build()

    /** 準備ができる前に頼まれた言葉。準備ができたら読む */
    private var waiting: String? = null
    private var initialized = false
    private var usable = false
    private var closed = false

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

                override fun onDone(utteranceId: String?) = releaseFocus()

                override fun onStop(utteranceId: String?, interrupted: Boolean) = releaseFocus()

                @Deprecated("新しい onError(utteranceId, errorCode) からも呼ばれる")
                override fun onError(utteranceId: String?) = releaseFocus()
            },
        )
        usable = true
        waiting?.let(::speak)
        waiting = null
    }

    /** [text] を読む。前の言葉を読んでいる途中なら、それを止めて読み直す */
    fun speak(text: String) {
        if (closed) return
        if (!initialized) {
            waiting = text
            return
        }
        if (!usable) return
        problem = if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) "メディアの音量が0になっています" else null
        audio.requestAudioFocus(focus)
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, text) != TextToSpeech.SUCCESS) {
            releaseFocus()
            problem = "読み上げられませんでした。もう一度押してください"
        }
    }

    fun stop() {
        waiting = null
        if (!usable) return
        tts.stop()
        // 音量などの一時的な注意は、次の単語に残さない
        problem = null
    }

    fun close() {
        stop()
        closed = true
        releaseFocus()
        tts.shutdown()
    }

    private fun releaseFocus() {
        audio.abandonAudioFocusRequest(focus)
    }
}
