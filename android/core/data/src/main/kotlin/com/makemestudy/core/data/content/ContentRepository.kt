package com.makemestudy.core.data.content

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.makemestudy.core.data.di.IoDispatcher
import com.makemestudy.core.data.question.DownloadedPackStore
import com.makemestudy.core.data.question.InvalidQuestionPackException
import com.makemestudy.core.data.question.QuestionPackParser
import com.makemestudy.core.data.question.QuestionSource
import com.makemestudy.core.model.ContentStatus
import com.makemestudy.core.model.ContentSyncResult
import java.io.IOException
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import okhttp3.ResponseBody
import retrofit2.HttpException

/** 問題パックのダウンロード */
interface ContentRepository {
    val status: Flow<ContentStatus>

    /** 配信元の一覧と見比べて、新しいパックを入れ、変わったパックを入れ直し、配信が終わったパックを消す */
    suspend fun sync(): ContentSyncResult
}

@Singleton
internal class DefaultContentRepository @Inject constructor(
    private val api: ContentApi,
    private val store: DownloadedPackStore,
    private val parser: QuestionPackParser,
    private val source: QuestionSource,
    private val preferences: DataStore<Preferences>,
    private val clock: Clock,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ContentRepository {

    private val syncLock = Mutex()
    private val syncing = MutableStateFlow(false)

    /** 問題の数などは、更新のたびに読み直す（[changes] が変わるたび） */
    private val changes = MutableStateFlow(0)

    override val status: Flow<ContentStatus> =
        combine(preferences.data, syncing, changes) { prefs, isSyncing, _ ->
            ContentStatus(
                totalQuestions = source.allQuestions().size,
                downloadedPacks = withContext(ioDispatcher) { store.installedHashes().size },
                lastSyncedAt = prefs[LAST_SYNCED_AT]?.let(Instant::ofEpochMilli),
                lastError = prefs[LAST_ERROR],
                skippedPacks = source.skippedPacks(),
                syncing = isSyncing,
            )
        }

    override suspend fun sync(): ContentSyncResult = syncLock.withLock {
        syncing.value = true
        try {
            val result = try {
                download()
            } catch (e: IOException) {
                ContentSyncResult.Failure("ネットにつながりませんでした（${e.message ?: e::class.simpleName}）")
            } catch (e: HttpException) {
                ContentSyncResult.Failure("配信元から問題の一覧をもらえませんでした（HTTP ${e.code()}）")
            } catch (e: SerializationException) {
                ContentSyncResult.Failure("問題の一覧の形式がまちがっています（${e.message}）")
            }
            preferences.edit { prefs ->
                when (result) {
                    is ContentSyncResult.Success -> {
                        prefs[LAST_SYNCED_AT] = clock.millis()
                        prefs.remove(LAST_ERROR)
                    }

                    is ContentSyncResult.Failure -> prefs[LAST_ERROR] = result.message
                }
            }
            result
        } finally {
            syncing.value = false
        }
    }

    private suspend fun download(): ContentSyncResult {
        val index = api.index()
        if (index.schemaVersion > SUPPORTED_INDEX_VERSION) {
            return ContentSyncResult.Failure("問題の一覧が新しい形式です。アプリを更新してください")
        }
        val installed = withContext(ioDispatcher) { store.installedHashes() }
        val keep = mutableSetOf<String>()
        val rejected = mutableListOf<String>()
        var added = 0
        var updated = 0

        index.packs.forEach { entry ->
            val packId = entry.packId
            if (installed[packId] == entry.sha256) {
                keep += packId
                return@forEach
            }
            try {
                val bytes = fetch(entry)
                parser.parse(bytes.decodeToString()).also { pack ->
                    if (pack.packId != packId) {
                        throw InvalidQuestionPackException("一覧の packId とファイルの packId がちがう: ${pack.packId}")
                    }
                }
                withContext(ioDispatcher) { store.write(packId, bytes) }
                keep += packId
                if (packId in installed) updated++ else added++
            } catch (e: InvalidQuestionPackException) {
                rejected += "$packId: ${e.message}"
                // 前に入れた版があれば、そちらを使い続ける
                if (packId in installed) keep += packId
            }
        }

        val removed = installed.keys - keep
        withContext(ioDispatcher) { removed.forEach(store::delete) }
        source.reload()
        changes.update { it + 1 }
        return ContentSyncResult.Success(added = added, updated = updated, removed = removed.size, rejected = rejected)
    }

    /** パックを1つ取ってきて、一覧に書かれたハッシュと合うか確かめる */
    private suspend fun fetch(entry: PackEntryDto): ByteArray {
        if (!SAFE_PATH.matches(entry.path)) throw InvalidQuestionPackException("パスに使えない文字がある: ${entry.path}")
        val bytes = api.download(entry.path).use { body -> withContext(ioDispatcher) { body.readLimited() } }
        val actual = DownloadedPackStore.sha256(bytes)
        if (actual != entry.sha256) {
            throw InvalidQuestionPackException("ファイルが一覧と合わない（届く途中で壊れたか、配信元の更新中）")
        }
        return bytes
    }

    /** 大きすぎるファイルは読まない（まちがって巨大なファイルを置いても、スマホの容量を使い切らない） */
    private fun ResponseBody.readLimited(): ByteArray {
        val source = source()
        if (source.request(MAX_PACK_BYTES + 1)) throw InvalidQuestionPackException("ファイルが大きすぎる")
        return source.buffer.readByteArray()
    }

    private companion object {
        const val SUPPORTED_INDEX_VERSION = 1
        const val MAX_PACK_BYTES = 5L * 1024 * 1024

        /** packs/ の中の .json だけ（../ などで配信元の外を指せないようにする） */
        val SAFE_PATH = Regex("packs/[a-z0-9][a-z0-9-]*\\.json")

        val LAST_SYNCED_AT = longPreferencesKey("content_last_synced_at_ms")
        val LAST_ERROR = stringPreferencesKey("content_last_error")
    }
}
