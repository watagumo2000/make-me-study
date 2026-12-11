package com.makemestudy.core.data.question

import android.content.Context
import android.util.Log
import com.makemestudy.core.data.di.IoDispatcher
import com.makemestudy.core.domain.quiz.ReverseVocabulary
import com.makemestudy.core.domain.quiz.Translations
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.Sentence
import com.makemestudy.core.model.Word
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 問題データの読み込み元 */
interface QuestionSource {
    suspend fun allQuestions(): List<Question>

    /** ダウンロードしたパックのうち、読み込めなかったもの（「packId: 理由」の形） */
    suspend fun skippedPacks(): List<String>

    /** ダウンロードしたパックが変わったときに呼ぶ。次に問題を取り出すときに読み直す */
    suspend fun reload()
}

/**
 * アプリに同梱したパック（assets/questions）と、ダウンロードしたパック（[DownloadedPackStore]）から問題を読む。
 * 1回読んだらメモリに持っておく。
 *
 * - ダウンロードしたパックの packId が同梱のパックと同じなら、同梱の方の代わりに使う
 *   （アプリを入れ直さずに、同梱の問題のまちがいを直せる）
 * - ダウンロードしたパックが読めない、またはほかのパックと問題の id が重なるときは、そのパックだけ使わない
 * - 同梱のパックに問題があるのは作る側のまちがいなので、例外にする（テストで見つける）
 */
@Singleton
internal class DefaultQuestionSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val parser: QuestionPackParser,
    private val downloadedPacks: DownloadedPackStore,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : QuestionSource {

    private data class Loaded(val questions: List<Question>, val skipped: List<String>)

    private val loadLock = Mutex()
    private var cache: Loaded? = null

    override suspend fun allQuestions(): List<Question> = loaded().questions

    override suspend fun skippedPacks(): List<String> = loaded().skipped

    override suspend fun reload() {
        loadLock.withLock { cache = null }
    }

    private suspend fun loaded(): Loaded = loadLock.withLock {
        cache ?: withContext(ioDispatcher) { load() }.also { cache = it }
    }

    private fun load(): Loaded {
        val bundled = bundledPacks()
        val skipped = mutableListOf<String>()
        val downloaded = downloadedPacks.readAll().mapNotNull { (packId, text) ->
            try {
                parser.parse(text).also { check(it.packId == packId) { "ファイル名と packId がちがう" } }
            } catch (e: InvalidQuestionPackException) {
                skipped += "$packId: ${e.message}"
                null
            } catch (e: IllegalStateException) {
                skipped += "$packId: ${e.message}"
                null
            }
        }
        val replaced = downloaded.map { it.packId }.toSet()

        val questions = mutableListOf<Question>()
        val words = mutableListOf<Word>()
        val sentences = mutableListOf<Sentence>()
        val ids = mutableSetOf<String>()
        bundled.filter { it.packId !in replaced }.forEach { pack ->
            val duplicated = pack.ids.filter { it in ids }
            check(duplicated.isEmpty()) { "問題の id が重複している: $duplicated" }
            questions += pack.questions
            words += pack.words
            sentences += pack.sentences
            ids += pack.ids
        }
        downloaded.forEach { pack ->
            val duplicated = pack.ids.filter { it in ids }
            if (duplicated.isEmpty()) {
                questions += pack.questions
                words += pack.words
                sentences += pack.sentences
                ids += pack.ids
            } else {
                skipped += "${pack.packId}: ほかのパックと問題の id が重なっている: ${duplicated.take(MAX_LISTED)}"
            }
        }
        skipped.forEach { Log.w(TAG, "問題パックを読み込まなかった: $it") }
        // 単語は、問題データにない逆向き（英→日 なら 日→英）も作って、両方向で覚えられるようにする
        // 単語リストからも問題を作る
        // 英訳・和訳は、文のリストと語順並べ替えの問題から作る
        val completed = Translations.complete(ReverseVocabulary.complete(questions, words), sentences)
        return Loaded(completed, skipped)
    }

    private fun bundledPacks(): List<QuestionPack> {
        val files = context.assets.list(DIRECTORY).orEmpty().filter { it.endsWith(".json") }.sorted()
        return files.map { file ->
            val text = context.assets.open("$DIRECTORY/$file").bufferedReader().use { it.readText() }
            parser.parse(text)
        }
    }

    private companion object {
        const val TAG = "QuestionSource"
        const val DIRECTORY = "questions"
        const val MAX_LISTED = 5
    }
}
