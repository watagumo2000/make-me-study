package com.makemestudy.core.testing

import com.makemestudy.core.data.repository.SpeechSettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow

class FakeSpeechSettingsRepository(initial: Boolean = false) : SpeechSettingsRepository {
    override val autoSpeak = MutableStateFlow(initial)

    override suspend fun setAutoSpeak(enabled: Boolean) {
        autoSpeak.value = enabled
    }
}
