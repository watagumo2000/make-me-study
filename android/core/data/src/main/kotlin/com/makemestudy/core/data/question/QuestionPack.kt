package com.makemestudy.core.data.question

import com.makemestudy.core.model.Passage
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
import javax.inject.Inject
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** 読み込んだ問題パック1つ */
data class QuestionPack(val packId: String, val schemaVersion: Int, val questions: List<Question>)

/** 問題パックの形式がまちがっている */
class InvalidQuestionPackException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * 問題パック（JSON の文字列）を読んで、形式を確かめる。
 * 同梱のパックとダウンロードしたパックの両方に使う。
 */
class QuestionPackParser @Inject constructor(private val json: Json) {

    /** @throws InvalidQuestionPackException JSON の形がちがう、知らない種類の問題がある、id が重複しているなど */
    fun parse(text: String): QuestionPack {
        val dto = try {
            json.decodeFromString<QuestionPackDto>(text)
        } catch (e: SerializationException) {
            throw InvalidQuestionPackException("JSON の形式がまちがっている: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw InvalidQuestionPackException("JSON の形式がまちがっている: ${e.message}", e)
        }
        if (dto.schemaVersion > SUPPORTED_SCHEMA_VERSION) {
            throw InvalidQuestionPackException("${dto.packId}: このアプリが読めない新しい形式（schemaVersion ${dto.schemaVersion}）")
        }
        if (!PACK_ID.matches(dto.packId)) throw InvalidQuestionPackException("packId に使えない文字がある: ${dto.packId}")
        val questions = try {
            dto.toModels()
        } catch (e: IllegalArgumentException) {
            // 知らない問題の種類（valueOf）や、Question の検査（選択肢の数など）に引っかかった
            throw InvalidQuestionPackException("${dto.packId}: ${e.message}", e)
        }
        val duplicated = questions.groupBy { it.id }.filterValues { it.size > 1 }.keys
        if (duplicated.isNotEmpty()) throw InvalidQuestionPackException("${dto.packId}: id が重複している: $duplicated")
        return QuestionPack(dto.packId, dto.schemaVersion, questions)
    }

    companion object {
        /** このアプリが読める問題パックの形式の、いちばん新しいバージョン */
        const val SUPPORTED_SCHEMA_VERSION = 1

        /** packId はファイル名にも使うので、英小文字・数字・ハイフンだけ */
        val PACK_ID = Regex("[a-z0-9][a-z0-9-]{0,63}")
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

/**
 * 長文の本文と、その設問。
 *
 * @property type 設問の種類。READING_COMPREHENSION（Part 7 の読解）か TEXT_COMPLETION（Part 6 の穴埋め）
 */
@Serializable
internal data class PassageDto(
    val id: String,
    val type: String = "READING_COMPREHENSION",
    val level: Int,
    val title: String,
    val text: String,
    val questions: List<PassageQuestionDto>,
) {
    fun toModels(): List<Question> {
        val questionType = QuestionType.valueOf(type)
        require(questionType.usesPassage) { "$id: 本文につけられない種類: $type" }
        val passage = Passage(id = id, level = level, title = title, text = text, questionCount = questions.size)
        return questions.map { q ->
            Question(
                id = q.id,
                type = questionType,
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

/** 長文の設問。種類とレベルは本文から決まるので書かない */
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
    /** 正解の位置。語順並べ替えは choices に正しい順で書くので不要 */
    val answer: Int = 0,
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
