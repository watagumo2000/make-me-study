package com.makemestudy.core.data.question

import android.content.Context
import com.makemestudy.core.data.di.IoDispatcher
import com.makemestudy.core.model.Passage
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 問題データの読み込み元 */
interface QuestionSource {
    suspend fun allQuestions(): List<Question>
}

/**
 * アプリに同梱した assets/questions フォルダの JSON ファイルから問題を読む。
 * 1回読んだらメモリに持っておく。
 */
@Singleton
internal class AssetQuestionSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val json: Json,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : QuestionSource {

    private val loadLock = Mutex()
    private var cache: List<Question>? = null

    override suspend fun allQuestions(): List<Question> = loadLock.withLock {
        cache ?: withContext(ioDispatcher) { load() }.also { cache = it }
    }

    private fun load(): List<Question> {
        val files = context.assets.list(DIRECTORY).orEmpty().filter { it.endsWith(".json") }.sorted()
        val questions = files.flatMap { file ->
            val text = context.assets.open("$DIRECTORY/$file").bufferedReader().use { it.readText() }
            json.decodeFromString<QuestionPackDto>(text).toModels()
        }
        val duplicated = questions.groupBy { it.id }.filterValues { it.size > 1 }.keys
        check(duplicated.isEmpty()) { "問題の id が重複している: $duplicated" }
        return questions
    }

    private companion object {
        const val DIRECTORY = "questions"
    }
}

/**
 * 問題パック（JSON ファイル1つ）の形式。
 * 単独の問題は questions に、読解問題は passages に（本文ごとに設問をまとめて）書く。
 */
@Serializable
internal data class QuestionPackDto(
    val schemaVersion: Int,
    val packId: String,
    val questions: List<QuestionDto> = emptyList(),
    val passages: List<PassageDto> = emptyList(),
) {
    fun toModels(): List<Question> = questions.map { it.toModel() } + passages.flatMap { it.toModels() }
}

/** 読解問題の本文と、その設問 */
@Serializable
internal data class PassageDto(
    val id: String,
    val level: Int,
    val title: String,
    val text: String,
    val questions: List<PassageQuestionDto>,
) {
    fun toModels(): List<Question> {
        val passage = Passage(id = id, level = level, title = title, text = text)
        return questions.map { q ->
            Question(
                id = q.id,
                type = QuestionType.READING_COMPREHENSION,
                level = level,
                prompt = q.prompt,
                choices = q.choices,
                answerIndex = q.answer,
                explanation = q.explanation,
                tags = q.tags,
                passage = passage,
            )
        }
    }
}

/** 読解問題の設問。種類とレベルは本文から決まるので書かない */
@Serializable
internal data class PassageQuestionDto(
    val id: String,
    val prompt: String,
    val choices: List<String>,
    val answer: Int,
    val explanation: String,
    val tags: List<String> = emptyList(),
)

@Serializable
internal data class QuestionDto(
    val id: String,
    val type: String,
    val level: Int,
    val prompt: String,
    val choices: List<String>,
    val answer: Int,
    val explanation: String,
    val tags: List<String> = emptyList(),
) {
    fun toModel() = Question(
        id = id,
        type = QuestionType.valueOf(type),
        level = level,
        prompt = prompt,
        choices = choices,
        answerIndex = answer,
        explanation = explanation,
        tags = tags,
    )
}
