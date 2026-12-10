package com.makemestudy.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.makemestudy.core.data.repository.DataStoreExclusionSettingsRepository
import com.makemestudy.core.testing.FakeInstalledAppsSource
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** DataStore は Android に依存しないので、Robolectric なしで PC 上のファイルを使ってテストできる */
class ExclusionSettingsRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val apps = FakeInstalledAppsSource(suggested = setOf("camera", "maps"))

    private fun TestScope.repository() = DataStoreExclusionSettingsRepository(
        dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            File(tempFolder.root, "settings.preferences_pb")
        },
        appsSource = apps,
        ioDispatcher = StandardTestDispatcher(testScheduler),
    )

    @Test
    fun `一度も変更していなければ、おすすめの初期値を返す`() = runTest {
        assertEquals(setOf("camera", "maps"), repository().excludedPackages.first())
    }

    @Test
    fun `除外を追加すると、初期値に追加される`() = runTest {
        val repository = repository()

        repository.setExcluded("bank", excluded = true)

        assertEquals(setOf("camera", "maps", "bank"), repository.excludedPackages.first())
    }

    @Test
    fun `初期値のアプリも外せる`() = runTest {
        val repository = repository()

        repository.setExcluded("maps", excluded = false)

        assertEquals(setOf("camera"), repository.excludedPackages.first())
    }

    @Test
    fun `一度変更した後は、おすすめが変わっても保存した内容を使う`() = runTest {
        val repository = repository()
        repository.setExcluded("bank", excluded = true)

        apps.suggested = setOf("other")

        assertEquals(setOf("camera", "maps", "bank"), repository.excludedPackages.first())
    }
}
