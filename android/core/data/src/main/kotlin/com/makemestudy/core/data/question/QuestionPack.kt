package com.makemestudy.core.data.question

import com.makemestudy.core.domain.quiz.ReverseVocabulary
import com.makemestudy.core.domain.quiz.Translations
import com.makemestudy.core.model.Passage
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
import com.makemestudy.core.model.Sentence
import com.makemestudy.core.model.Word
import javax.inject.Inject
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * 読み込んだ問題パック1つ。
 *
 * @property words 単語リスト。問題（英→日・日→英）はアプリが作る（[ReverseVocabulary.complete]）
 * @property sentences 英訳・和訳の文。問題はアプリが作る（[Translations.complete]）
 */
data class QuestionPack(
    val packId: String,
    val schemaVersion: Int,
    val questions: List<Question>,
    val words: List<Word> = emptyList(),
    val sentences: List<Sentence> = emptyList(),
) {
    /** このパックが使う id（問題の id と、単語リスト・文から作る問題の id） */
    val ids: List<String>
        get() = questions.map { it.id } + words.map(ReverseVocabulary::idOf) + sentences.flatMap(Translations::idsOf)
}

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
        val pack = try {
            QuestionPack(
                packId = dto.packId,
                schemaVersion = dto.schemaVersion,
                questions = dto.toModels(),
                words = dto.words.map { it.toModel() },
                sentences = dto.sentences.map { it.toModel() },
            )
        } catch (e: IllegalArgumentException) {
            // 知らない問題の種類（valueOf）や、Question・Word の検査（選択肢の数など）に引っかかった
            throw InvalidQuestionPackException("${dto.packId}: ${e.message}", e)
        }
        val duplicated = pack.ids.groupBy { it }.filterValues { it.size > 1 }.keys
        if (duplicated.isNotEmpty()) throw InvalidQuestionPackException("${dto.packId}: id が重複している: $duplicated")
        return pack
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
 * 単独の問題は questions に、読解問題は passages に（本文ごとに設問をまとめて）、単語リストは words に、
 * 英訳・和訳の文は sentences に書く。
 * （words と sentences は後から足した。古いアプリは知らない項目を読み飛ばすので、schemaVersion は 1 のまま）
 */
@Serializable
internal data class QuestionPackDto(
    val schemaVersion: Int,
    val packId: String,
    val questions: List<QuestionDto> = emptyList(),
    val passages: List<PassageDto> = emptyList(),
    val words: List<WordDto> = emptyList(),
    val sentences: List<SentenceDto> = emptyList(),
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
    /** 本文の日本語訳 */
    val translation: String? = null,
    val questions: List<PassageQuestionDto>,
) {
    fun toModels(): List<Question> {
        val questionType = QuestionType.valueOf(type)
        require(questionType.usesPassage) { "$id: 本文につけられない種類: $type" }
        val passage = Passage(
            id = id,
            level = level,
            title = title,
            text = text,
            questionCount = questions.size,
            translation = translation,
        )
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
                translation = q.translation,
                choiceNotes = q.choiceNotes,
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
    val translation: String? = null,
    val choiceNotes: List<String> = emptyList(),
)

/** 単語リストの単語。項目名は短くする（数千語を書くので） */
@Serializable
internal data class WordDto(
    val en: String,
    val ja: String,
    val level: Int,
    val note: String? = null,
    val similar: List<String> = emptyList(),
) {
    fun toModel() = Word(english = en, japanese = ja, level = level, note = note, similar = similar)
}

/** 英訳・和訳の文 */
@Serializable
internal data class SentenceDto(
    val id: String,
    val en: String,
    val ja: String,
    val level: Int,
    val note: String? = null,
) {
    fun toModel() = Sentence(id = id, english = en, japanese = ja, level = level, note = note)
}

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
    /** 語順並べ替えの、ほかの正しい並び */
    val alternatives: List<String> = emptyList(),
    val translation: String? = null,
    val choiceNotes: List<String> = emptyList(),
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
        alternatives = alternatives,
        translation = translation,
        choiceNotes = choiceNotes,
    )
}
