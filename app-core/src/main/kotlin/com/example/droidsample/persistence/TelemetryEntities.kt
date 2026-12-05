package com.example.droidsample.persistence

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

/**
 * Severity classification for persisted device telemetry events.
 */
enum class Severity {
    DEBUG,
    INFO,
    WARN,
    ERROR,
    CRITICAL,
}

/**
 * Primary Room entity storing device telemetry events.
 */
@Entity(
    tableName = "device_events",
    indices = [
        Index(value = ["domain"]),
        Index(value = ["created_at_ms"]),
    ],
)
data class DeviceEventEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "domain")
    val domain: String,
    @ColumnInfo(name = "event_type")
    val eventType: String,
    @ColumnInfo(name = "payload_json")
    val payloadJson: String,
    @ColumnInfo(name = "severity")
    val severity: Severity = Severity.INFO,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long = System.currentTimeMillis(),
)

/**
 * FTS4 virtual table backed by [DeviceEventEntity] for fast full-text search across
 * domain, event type, and JSON payload contents.
 */
@Fts4(contentEntity = DeviceEventEntity::class)
@Entity(tableName = "device_events_fts")
data class DeviceEventFtsEntity(
    @ColumnInfo(name = "domain")
    val domain: String,
    @ColumnInfo(name = "event_type")
    val eventType: String,
    @ColumnInfo(name = "payload_json")
    val payloadJson: String,
)

/**
 * Room type converters for [Severity] enums and string lists.
 */
class PersistenceConverters {

    @TypeConverter
    fun fromSeverity(severity: Severity): String = severity.name

    @TypeConverter
    fun toSeverity(value: String): Severity =
        runCatching { Severity.valueOf(value) }.getOrDefault(Severity.INFO)

    @TypeConverter
    fun fromStringList(values: List<String>?): String =
        values?.joinToString(separator = LIST_DELIMITER).orEmpty()

    @TypeConverter
    fun toStringList(serialized: String?): List<String> =
        if (serialized.isNullOrEmpty()) emptyList() else serialized.split(LIST_DELIMITER)

    private companion object {
        // ASCII Unit Separator avoids collisions with commas or spaces in serialized values.
        const val LIST_DELIMITER = "\u001F"
    }
}
