package com.makemestudy.core.data.question

import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton

/** ダウンロードした問題パックを置くフォルダ */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DownloadedPacksDirectory

/**
 * ダウンロードした問題パックの保存先。1パック = 1ファイル（`<packId>.json`）。
 * アプリ専用のフォルダ（filesDir）に置くので、ほかのアプリからは見えない。
 */
@Singleton
class DownloadedPackStore @Inject constructor(@param:DownloadedPacksDirectory private val directory: File) {

    /** 保存しているパックの packId と、その中身の SHA-256（16進数の小文字） */
    fun installedHashes(): Map<String, String> =
        packFiles().associate { file -> file.nameWithoutExtension to sha256(file.readBytes()) }

    /** 保存しているパックの中身（packId の順） */
    fun readAll(): List<Pair<String, String>> =
        packFiles().sortedBy { it.name }.map { it.nameWithoutExtension to it.readText() }

    /**
     * パックを保存する。一時ファイルに書いてから名前を変えるので、
     * 書いている途中でアプリが落ちても、壊れたファイルが残らない。
     */
    fun write(packId: String, bytes: ByteArray) {
        require(QuestionPackParser.PACK_ID.matches(packId)) { "packId に使えない文字がある: $packId" }
        directory.mkdirs()
        val temporary = File(directory, "$packId$TEMPORARY_SUFFIX")
        temporary.writeBytes(bytes)
        check(temporary.renameTo(File(directory, "$packId$EXTENSION"))) { "$packId: 保存に失敗した" }
    }

    fun delete(packId: String) {
        File(directory, "$packId$EXTENSION").delete()
    }

    private fun packFiles(): List<File> =
        directory.listFiles { file -> file.isFile && file.name.endsWith(EXTENSION) }.orEmpty().toList()

    companion object {
        private const val EXTENSION = ".json"
        private const val TEMPORARY_SUFFIX = ".json.tmp"

        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
