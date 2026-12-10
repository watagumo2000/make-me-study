package com.makemestudy.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.makemestudy.core.data.apps.InstalledAppsSource
import com.makemestudy.core.data.di.IoDispatcher
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** ユーザーが選んだ除外アプリ（使っても時間が減らないアプリ） */
interface ExclusionSettingsRepository {
    /** 除外しているアプリのパッケージ名。まだ一度も変更していなければ、おすすめの初期値 */
    val excludedPackages: Flow<Set<String>>

    suspend fun setExcluded(packageName: String, excluded: Boolean)
}

/**
 * DataStore（端末に保存する小さな設定ファイル。Web でいう localStorage）に保存する。
 * 一度も変更していないうちは何も保存せず、おすすめの初期値を返す。
 */
internal class DataStoreExclusionSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val appsSource: InstalledAppsSource,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ExclusionSettingsRepository {

    override val excludedPackages: Flow<Set<String>> = dataStore.data
        .map { preferences -> preferences[EXCLUDED_PACKAGES] ?: suggestedDefaults() }
        .distinctUntilChanged()

    override suspend fun setExcluded(packageName: String, excluded: Boolean) {
        val defaults = suggestedDefaults()
        dataStore.edit { preferences ->
            val current = preferences[EXCLUDED_PACKAGES] ?: defaults
            preferences[EXCLUDED_PACKAGES] = if (excluded) current + packageName else current - packageName
        }
    }

    private suspend fun suggestedDefaults(): Set<String> =
        withContext(ioDispatcher) { appsSource.suggestedExcludedPackages() }

    private companion object {
        val EXCLUDED_PACKAGES = stringSetPreferencesKey("excluded_packages")
    }
}
