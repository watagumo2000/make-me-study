package com.makemestudy.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.makemestudy.core.data.apps.InstalledAppsSource
import com.makemestudy.core.data.di.IoDispatcher
import com.makemestudy.core.data.repository.ExclusionSettingsRepository
import com.makemestudy.core.data.repository.TimeAccountRepository
import com.makemestudy.core.model.InstalledApp
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class ExclusionSettingsViewModel @Inject constructor(
    installedApps: InstalledAppsSource,
    private val exclusionSettings: ExclusionSettingsRepository,
    timeAccountRepository: TimeAccountRepository,
    @IoDispatcher ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    /** 端末のアプリ（このアプリとホーム画面を除く）と、必ず使えるアプリ。画面を開いたときに1回だけ調べる */
    private val deviceApps = flow {
        val launchers = installedApps.launcherPackages()
        val apps = installedApps.launchableApps().filter { it.packageName !in launchers }
        emit(DeviceApps(apps, installedApps.alwaysAllowedPackages()))
    }.flowOn(ioDispatcher)

    private val query = MutableStateFlow("")

    val uiState: StateFlow<ExclusionSettingsUiState> = combine(
        deviceApps,
        exclusionSettings.excludedPackages,
        timeAccountRepository.account,
        query,
    ) { device, excluded, account, query ->
        val rows = device.apps
            .filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }
            .map { app ->
                val locked = app.packageName in device.alwaysAllowed
                val isExcluded = locked || app.packageName in excluded
                AppRow(
                    packageName = app.packageName,
                    label = app.label,
                    excluded = isExcluded,
                    locked = locked,
                    // 時間切れの間は、除外を増やせない（外すことはできる）
                    toggleEnabled = !locked && (isExcluded || !account.isBlocked),
                )
            }
            // 必ず使えるアプリ → 除外しているアプリ → その他 の順（それぞれの中は表示名の順のまま）
            .sortedBy { row ->
                when {
                    row.locked -> 0
                    row.excluded -> 1
                    else -> 2
                }
            }
        ExclusionSettingsUiState.Ready(apps = rows, query = query, blocked = account.isBlocked)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExclusionSettingsUiState.Loading)

    fun setQuery(text: String) {
        query.value = text
    }

    fun setExcluded(row: AppRow, excluded: Boolean) {
        if (!row.toggleEnabled) return
        viewModelScope.launch { exclusionSettings.setExcluded(row.packageName, excluded) }
    }

    private data class DeviceApps(val apps: List<InstalledApp>, val alwaysAllowed: Set<String>)
}
