package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        OwnerProfileEntity::class,
        TrackedAppEntity::class,
        ReleaseEntity::class,
        ActivityLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class PatchBoxDatabase : RoomDatabase() {
    abstract fun dao(): PatchBoxDao

    companion object {
        @Volatile
        private var INSTANCE: PatchBoxDatabase? = null

        fun getInstance(context: Context): PatchBoxDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PatchBoxDatabase::class.java,
                    "patchbox_db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
