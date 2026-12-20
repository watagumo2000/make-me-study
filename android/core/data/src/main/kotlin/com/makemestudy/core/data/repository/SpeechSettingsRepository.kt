package com.makemestudy.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** 発音の読み上げの設定 */
interface SpeechSettingsRepository {
    /** 単語を自動で読み上げるか。電車の中などで急に鳴らないよう、初めはオフ */
    val autoSpeak: Flow<Boolean>

    suspend fun setAutoSpeak(enabled: Boolean)
}

internal class DataStoreSpeechSettingsRepository @Inject constructor(private val dataStore: DataStore<Preferences>) :
    SpeechSettingsRepository {

    override val autoSpeak: Flow<Boolean> = dataStore.data.map { it[AUTO_SPEAK] ?: false }.distinctUntilChanged()

    override suspend fun setAutoSpeak(enabled: Boolean) {
        dataStore.edit { it[AUTO_SPEAK] = enabled }
    }

    private companion object {
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
    }
}
