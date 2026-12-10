package com.makemestudy.core.data

import android.content.Context
import com.makemestudy.core.data.question.DefaultQuestionSource
import com.makemestudy.core.data.question.DownloadedPackStore
import com.makemestudy.core.data.question.QuestionPackParser
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.serialization.json.Json

internal val testJson = Json { ignoreUnknownKeys = true }

/** ダウンロードしたパックの置き場所（Robolectric はテストごとに filesDir を新しく作る） */
internal fun downloadedPackStore(context: Context) = DownloadedPackStore(File(context.filesDir, "question-packs"))

/** 同梱の問題データと、[store] のダウンロードしたパックを読む、本物の読み込み元 */
internal fun questionSource(
    context: Context,
    dispatcher: CoroutineDispatcher,
    store: DownloadedPackStore = downloadedPackStore(context),
) = DefaultQuestionSource(context, QuestionPackParser(testJson), store, dispatcher)
