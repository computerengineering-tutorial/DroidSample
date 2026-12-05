package com.example.droidsample.persistence

import androidx.paging.PagingSource
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Aggregated event count grouped by telemetry domain.
 */
data class DomainEventCount(
    @ColumnInfo(name = "domain")
    val domain: String,
    @ColumnInfo(name = "event_count")
    val count: Int,
)

/**
 * Data Access Object for querying, searching, and paging [DeviceEventEntity] records.
 */
@Dao
interface DeviceEventDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: DeviceEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(events: List<DeviceEventEntity>): List<Long>

    @Query("SELECT * FROM device_events ORDER BY created_at_ms DESC LIMIT :limit")
    fun observeRecentEvents(limit: Int = 100): Flow<List<DeviceEventEntity>>

    @Query(
        """
        SELECT device_events.* FROM device_events
        JOIN device_events_fts ON device_events.id = device_events_fts.rowid
        WHERE device_events_fts MATCH :query
        ORDER BY device_events.created_at_ms DESC
        """,
    )
    fun searchEventsFts(query: String): Flow<List<DeviceEventEntity>>

    @Query("SELECT * FROM device_events WHERE domain = :domain ORDER BY created_at_ms DESC")
    fun pagingSourceByDomain(domain: String): PagingSource<Int, DeviceEventEntity>

    @Query("SELECT * FROM device_events ORDER BY created_at_ms DESC")
    fun pagingSourceAll(): PagingSource<Int, DeviceEventEntity>

    @Query("DELETE FROM device_events WHERE created_at_ms < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long): Int

    @Query("SELECT domain, COUNT(*) AS event_count FROM device_events GROUP BY domain ORDER BY event_count DESC")
    fun countByDomain(): Flow<List<DomainEventCount>>
}
