package com.makemestudy.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.makemestudy.core.data.repository.DataStoreSpeechSettingsRepository
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SpeechSettingsRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `自動の読み上げは初めはオフで、変えると保存される`() = runTest {
        val repository = DataStoreSpeechSettingsRepository(
            PreferenceDataStoreFactory.create(scope = backgroundScope) {
                File(tempFolder.root, "settings.preferences_pb")
            },
        )
        assertFalse(repository.autoSpeak.first())

        repository.setAutoSpeak(true)

        assertTrue(repository.autoSpeak.first())
    }
}
