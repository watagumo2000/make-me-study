package com.makemestudy.core.data.usage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * 時間の監視が最後に動いていた時刻（ズル対策）。
 *
 * 監視サービスが動いている間、ときどき今の時刻を書いておく（心拍のようなもの）。
 * 監視がオンに戻ったとき、最後の時刻から今までが「監視がオフだった間」になり、
 * その間に使っていた時間を端末の利用記録から計算して差し引く。
 */
@Singleton
class GuardHeartbeat @Inject constructor(private val dataStore: DataStore<Preferences>) {

    /** 最後に動いていた時刻。まだ一度も動いていなければ null */
    suspend fun lastAliveAt(): Instant? = dataStore.data.first()[LAST_ALIVE_AT]?.let(Instant::ofEpochMilli)

    suspend fun markAlive(at: Instant) {
        dataStore.edit { it[LAST_ALIVE_AT] = at.toEpochMilli() }
    }

    private companion object {
        val LAST_ALIVE_AT = longPreferencesKey("guard_last_alive_at_ms")
    }
}
