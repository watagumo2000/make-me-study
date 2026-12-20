package com.makemestudy.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.makemestudy.core.data.apps.InstalledAppsSource
import com.makemestudy.core.data.apps.PackageManagerAppsSource
import com.makemestudy.core.data.database.AnswerDao
import com.makemestudy.core.data.database.MakeMeStudyDatabase
import com.makemestudy.core.data.database.TimeAccountDao
import com.makemestudy.core.data.question.DefaultQuestionSource
import com.makemestudy.core.data.question.QuestionSource
import com.makemestudy.core.data.repository.DataStoreExclusionSettingsRepository
import com.makemestudy.core.data.repository.DataStoreSpeechSettingsRepository
import com.makemestudy.core.data.repository.DefaultQuestionRepository
import com.makemestudy.core.data.repository.DefaultStatsRepository
import com.makemestudy.core.data.repository.ExclusionSettingsRepository
import com.makemestudy.core.data.repository.QuestionRepository
import com.makemestudy.core.data.repository.RoomTimeAccountRepository
import com.makemestudy.core.data.repository.SpeechSettingsRepository
import com.makemestudy.core.data.repository.StatsRepository
import com.makemestudy.core.data.repository.TimeAccountRepository
import com.makemestudy.core.domain.economy.EconomyRules
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.time.ZoneId
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json

/** ファイル読み込みなど、待ち時間のある処理を動かすスレッド */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

/**
 * Hilt に「このインターフェースが欲しいと言われたら、この実装を渡す」と教える。
 * Web の DI コンテナでいう、トークンと実装クラスの登録に当たる。
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class RepositoryModule {
    @Binds
    abstract fun timeAccountRepository(impl: RoomTimeAccountRepository): TimeAccountRepository

    @Binds
    abstract fun questionRepository(impl: DefaultQuestionRepository): QuestionRepository

    @Binds
    abstract fun questionSource(impl: DefaultQuestionSource): QuestionSource

    @Binds
    abstract fun statsRepository(impl: DefaultStatsRepository): StatsRepository

    @Binds
    abstract fun installedAppsSource(impl: PackageManagerAppsSource): InstalledAppsSource

    @Binds
    abstract fun exclusionSettingsRepository(impl: DataStoreExclusionSettingsRepository): ExclusionSettingsRepository

    @Binds
    abstract fun speechSettingsRepository(impl: DataStoreSpeechSettingsRepository): SpeechSettingsRepository
}

/** 自分で組み立てる必要があるもの（コンストラクタに @Inject を付けられないもの）の作り方 */
@Module
@InstallIn(SingletonComponent::class)
internal object DataProvidersModule {

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): MakeMeStudyDatabase =
        Room.databaseBuilder(context, MakeMeStudyDatabase::class.java, "make-me-study.db").build()

    /** 設定の保存先。1つのファイルに対して DataStore は1つだけ作る（2つ作ると例外になる） */
    @Provides
    @Singleton
    fun preferencesDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }

    @Provides
    fun timeAccountDao(database: MakeMeStudyDatabase): TimeAccountDao = database.timeAccountDao()

    @Provides
    fun answerDao(database: MakeMeStudyDatabase): AnswerDao = database.answerDao()

    /** 現在時刻。テストでは時刻を自由に動かせる Clock に差し替える */
    @Provides
    @Singleton
    fun clock(): Clock = Clock.systemUTC()

    @Provides
    @Singleton
    fun economyRules(): EconomyRules = EconomyRules(zone = ZoneId.systemDefault())

    @Provides
    @Singleton
    fun json(): Json = Json { ignoreUnknownKeys = true }

    @Provides
    @IoDispatcher
    fun ioDispatcher(): CoroutineDispatcher = Dispatchers.IO
}
