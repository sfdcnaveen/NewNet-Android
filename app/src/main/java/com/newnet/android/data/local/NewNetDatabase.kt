package com.newnet.android.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ScrobbleEntity::class,
        PendingScrobbleEntity::class,
        DownloadEntity::class,
        CommandTemplateEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
abstract class NewNetDatabase : RoomDatabase() {
    abstract fun scrobbleDao(): ScrobbleDao
    abstract fun downloadDao(): DownloadDao
    abstract fun commandTemplateDao(): CommandTemplateDao

    companion object {
        @Volatile
        private var instance: NewNetDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN thumbnailUrl TEXT")
                db.execSQL("ALTER TABLE downloads ADD COLUMN optionsJson TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS command_templates (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        args TEXT NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS torrents (
                        infoHash TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        sourceUri TEXT NOT NULL,
                        saveDir TEXT NOT NULL,
                        status TEXT NOT NULL,
                        progress REAL NOT NULL DEFAULT 0,
                        totalBytes INTEGER NOT NULL DEFAULT 0,
                        downloadedBytes INTEGER NOT NULL DEFAULT 0,
                        downloadRateBps INTEGER NOT NULL DEFAULT 0,
                        uploadRateBps INTEGER NOT NULL DEFAULT 0,
                        numPeers INTEGER NOT NULL DEFAULT 0,
                        numSeeds INTEGER NOT NULL DEFAULT 0,
                        sequential INTEGER NOT NULL DEFAULT 0,
                        autoStopSeeding INTEGER NOT NULL DEFAULT 1,
                        resumeDataPath TEXT,
                        exported INTEGER NOT NULL DEFAULT 0,
                        errorMessage TEXT,
                        createdAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE torrents ADD COLUMN outputUri TEXT")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS torrents")
            }
        }

        fun getInstance(context: Context): NewNetDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    NewNetDatabase::class.java,
                    "newnet.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
