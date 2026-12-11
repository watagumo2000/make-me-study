package com.makemestudy.core.testing

import com.makemestudy.core.data.repository.GuardStatusRepository
import kotlinx.coroutines.flow.MutableStateFlow

class FakeGuardStatusRepository(enabled: Boolean = true, usageAccess: Boolean = true) : GuardStatusRepository {
    override val isGuardEnabled = MutableStateFlow(enabled)
    override val isUsageAccessGranted = MutableStateFlow(usageAccess)
}
