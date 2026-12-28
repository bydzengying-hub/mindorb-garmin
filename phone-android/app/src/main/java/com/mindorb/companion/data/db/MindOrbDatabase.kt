package com.mindorb.companion.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TelemetrySampleEntity::class,
        VoiceSessionEntity::class,
        BookmarkEntity::class,
        CommitmentEntity::class,
        MemoryNoteEntity::class,
        DailyReviewEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MindOrbDatabase : RoomDatabase() {
    abstract fun dao(): MindOrbDao

    companion object {
        @Volatile
        private var INSTANCE: MindOrbDatabase? = null

        fun getInstance(context: Context): MindOrbDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MindOrbDatabase::class.java,
                    "mindorb_memory.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
