package com.makemestudy.core.data.database

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * アプリのデータベース。
 * テーブルの構造を変えたら version を上げ、マイグレーション（既存データの移行）を書くこと。
 * 構造は schemas/ に JSON で書き出される。
 */
@Database(
    entities = [
        TimeAccountEntity::class,
        LedgerEntryEntity::class,
        AnswerEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class MakeMeStudyDatabase : RoomDatabase() {
    abstract fun timeAccountDao(): TimeAccountDao

    abstract fun answerDao(): AnswerDao
}
