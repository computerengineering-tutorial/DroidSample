package com.example.droidsample.persistence

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Singleton Room database backing DroidSample's telemetry log, FTS4 search index, and Paging 3 sources.
 */
@Database(
    entities = [
        DeviceEventEntity::class,
        DeviceEventFtsEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
@TypeConverters(PersistenceConverters::class)
abstract class DroidSampleDatabase : RoomDatabase() {

    abstract fun deviceEventDao(): DeviceEventDao

    companion object {
        const val DATABASE_NAME = "droidsample_telemetry.db"

        @Volatile
        private var instance: DroidSampleDatabase? = null

        /**
         * Schema migration from v1 (base `device_events` table) to v2 (adds FTS4 virtual table
         * `device_events_fts`, rebuilds the full-text index, and ensures `created_at_ms` index).
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE VIRTUAL TABLE IF NOT EXISTS `device_events_fts`
                    USING FTS4(`domain`, `event_type`, `payload_json`, content=`device_events`)
                    """.trimIndent(),
                )
                db.execSQL(
                    "INSERT INTO `device_events_fts`(`device_events_fts`) VALUES('rebuild')",
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_device_events_created_at_ms`
                    ON `device_events` (`created_at_ms`)
                    """.trimIndent(),
                )
            }
        }

        /**
         * Returns the process-wide [DroidSampleDatabase] singleton configured with WAL journaling,
         * [MIGRATION_1_2], and initial sample seed data on creation.
         */
        fun getInstance(context: Context): DroidSampleDatabase {
            return instance ?: synchronized(this) {
                instance ?: buildDatabase(context.applicationContext).also { instance = it }
            }
        }

        private fun buildDatabase(appContext: Context): DroidSampleDatabase {
            return Room.databaseBuilder(
                appContext,
                DroidSampleDatabase::class.java,
                DATABASE_NAME,
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(MIGRATION_1_2)
                .addCallback(PrepopulateCallback { instance })
                .build()
        }
    }

    private class PrepopulateCallback(
        private val databaseProvider: () -> DroidSampleDatabase?,
    ) : Callback() {

        private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            ioScope.launch {
                val dao = databaseProvider()?.deviceEventDao() ?: return@launch
                val now = System.currentTimeMillis()
                dao.insertAll(
                    listOf(
                        DeviceEventEntity(
                            domain = "system",
                            eventType = "DB_INITIALIZED",
                            payloadJson = """{"journal":"WAL","version":2}""",
                            severity = Severity.INFO,
                            createdAtMs = now,
                        ),
                        DeviceEventEntity(
                            domain = "connectivity",
                            eventType = "NETWORK_CAPABILITY_CHECK",
                            payloadJson = """{"transport":"validated","metered":false}""",
                            severity = Severity.DEBUG,
                            createdAtMs = now - 1_000L,
                        ),
                        DeviceEventEntity(
                            domain = "security",
                            eventType = "KEYSTORE_READY",
                            payloadJson = """{"hardwareBacked":true}""",
                            severity = Severity.INFO,
                            createdAtMs = now - 2_000L,
                        ),
                    ),
                )
            }
        }
    }
}
