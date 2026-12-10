package com.makemestudy.core.data.content

import kotlinx.serialization.Serializable
import okhttp3.ResponseBody
import retrofit2.http.GET
import retrofit2.http.Streaming
import retrofit2.http.Url

/**
 * 問題パックの配信元（GitHub の公開リポジトリの content/ フォルダ）。
 * Retrofit は、このインターフェースから HTTP の呼び出しを自動で作る。
 * Web でいう「API クライアントを型つきで定義する」もの（fetch を手で書かない）。
 */
interface ContentApi {
    /** 配信しているパックの一覧 */
    @GET("index.json")
    suspend fun index(): PackIndexDto

    /** パック1つ。[path] は index.json に書かれた、content/ からの相対パス */
    @Streaming
    @GET
    suspend fun download(@Url path: String): ResponseBody
}

/** content/index.json の形式。content/scripts/build-index.ts で作る */
@Serializable
data class PackIndexDto(val schemaVersion: Int, val packs: List<PackEntryDto>)

/**
 * @property path content/ からの相対パス（例：packs/toeic-l3-1.json）
 * @property sha256 ファイルの中身の SHA-256。届いたファイルが壊れていないか、中身が変わったかを確かめる
 */
@Serializable
data class PackEntryDto(val packId: String, val path: String, val sha256: String)
