package com.makemestudy.core.data.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * アプリのデータベース。
 * テーブルの構造を変えたら version を上げ、マイグレーション（既存データの移行）を書くこと。
 * 構造は schemas/ に JSON で書き出される。
 *
 * - version 2：解答に、答えるまでの時間（answers.response_ms）を追加。
 *   列を足すだけなので、Room が schemas/ の JSON を見比べて移行を自動で作る（AutoMigration）。
 *   Web でいう、ORM のマイグレーションファイルを自動生成するのと同じ
 * - version 3：英訳・和訳の10点満点の採点（answers.score）を追加
 * - version 4：勘で当たったという申告（answers.guessed）を追加
 */
@Database(
    entities = [
        TimeAccountEntity::class,
        LedgerEntryEntity::class,
        AnswerEntity::class,
    ],
    version = 4,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
    ],
)
abstract class MakeMeStudyDatabase : RoomDatabase() {
    abstract fun timeAccountDao(): TimeAccountDao

    abstract fun answerDao(): AnswerDao
}
