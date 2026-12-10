package com.makemestudy.core.data.di

import android.content.Context
import com.makemestudy.core.data.content.ContentApi
import com.makemestudy.core.data.content.ContentRepository
import com.makemestudy.core.data.content.DefaultContentRepository
import com.makemestudy.core.data.question.DownloadedPacksDirectory
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** 問題パックの配信元。GitHub の公開リポジトリのファイルを、そのまま取れる URL */
internal const val CONTENT_BASE_URL = "https://raw.githubusercontent.com/watagumo2000/make-me-study/main/content/"

@Module
@InstallIn(SingletonComponent::class)
internal object NetworkModule {

    @Provides
    @Singleton
    fun okHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun contentApi(client: OkHttpClient, json: Json): ContentApi = Retrofit.Builder()
        .baseUrl(CONTENT_BASE_URL)
        .client(client)
        // raw.githubusercontent.com は JSON を text/plain で返すが、変換には関係ない
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(ContentApi::class.java)

    @Provides
    @DownloadedPacksDirectory
    fun downloadedPacksDirectory(@ApplicationContext context: Context): File = File(context.filesDir, "question-packs")
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class ContentModule {
    @Binds
    abstract fun contentRepository(impl: DefaultContentRepository): ContentRepository
}
