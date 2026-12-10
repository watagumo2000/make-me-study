package com.makemestudy.core.testing

import com.makemestudy.core.data.repository.ExclusionSettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow

class FakeExclusionSettingsRepository(initial: Set<String> = emptySet()) : ExclusionSettingsRepository {
    override val excludedPackages = MutableStateFlow(initial)

    override suspend fun setExcluded(packageName: String, excluded: Boolean) {
        excludedPackages.value = if (excluded) {
            excludedPackages.value + packageName
        } else {
            excludedPackages.value - packageName
        }
    }
}
