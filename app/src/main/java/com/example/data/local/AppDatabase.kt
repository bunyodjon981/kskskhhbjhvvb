package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProtectedProfileEntity::class,
        ActionLogEntity::class,
        AnalyticsSnapshotEntity::class,
        SavedAccountEntity::class,
        ServicePackageEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_accounts` (
                        `userId` TEXT NOT NULL,
                        `username` TEXT NOT NULL,
                        `fullName` TEXT NOT NULL,
                        `profilePicUrl` TEXT NOT NULL,
                        `sessionId` TEXT NOT NULL,
                        `csrfToken` TEXT NOT NULL,
                        `cookiesRaw` TEXT NOT NULL,
                        `lastUsedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`userId`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `service_packages` (
                        `id` TEXT NOT NULL,
                        `serviceType` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `quantity` INTEGER NOT NULL,
                        `priceSom` INTEGER NOT NULL,
                        `active` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "profil_analiz.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
