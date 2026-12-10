package com.makemestudy.core.testing

import com.makemestudy.core.data.content.ContentRepository
import com.makemestudy.core.model.ContentStatus
import com.makemestudy.core.model.ContentSyncResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 問題パックのダウンロードの偽物。[nextResult] を返し、呼ばれた回数を数える */
class FakeContentRepository(
    initial: ContentStatus = ContentStatus(
        totalQuestions = 100,
        downloadedPacks = 0,
        lastSyncedAt = null,
        lastError = null,
        skippedPacks = emptyList(),
        syncing = false,
    ),
) : ContentRepository {
    private val _status = MutableStateFlow(initial)
    override val status: StateFlow<ContentStatus> = _status

    var nextResult: ContentSyncResult = ContentSyncResult.Success(
        added = 0,
        updated = 0,
        removed = 0,
        rejected = emptyList(),
    )
    var syncCount = 0
        private set

    override suspend fun sync(): ContentSyncResult {
        syncCount++
        return nextResult
    }

    fun setStatus(status: ContentStatus) {
        _status.value = status
    }
}
