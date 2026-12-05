package com.example.droidsample.persistence

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Repository exposing Room-backed Paging 3 streams, FTS4 full-text search, and a synthetic
 * in-memory [PagingSource] for demonstrating large-list pagination.
 */
class TelemetryPagingRepository(
    private val dao: DeviceEventDao,
) {

    /**
     * Streams paged [DeviceEventEntity] items, filtered by [domain] when non-blank.
     */
    fun pagedEventsByDomain(
        domain: String? = null,
        pageSize: Int = DEFAULT_PAGE_SIZE,
    ): Flow<PagingData<DeviceEventEntity>> = Pager(
        config = PagingConfig(
            pageSize = pageSize,
            enablePlaceholders = false,
        ),
        pagingSourceFactory = {
            if (domain.isNullOrBlank()) {
                dao.pagingSourceAll()
            } else {
                dao.pagingSourceByDomain(domain)
            }
        },
    ).flow

    /**
     * Streams synthetic log lines using [SyntheticLogPagingSource] to demonstrate Paging 3
     * over large in-memory or computed datasets.
     */
    fun pagedSyntheticLogs(
        totalItems: Int = DEFAULT_SYNTHETIC_TOTAL,
        pageSize: Int = DEFAULT_PAGE_SIZE,
    ): Flow<PagingData<String>> = Pager(
        config = PagingConfig(
            pageSize = pageSize,
            enablePlaceholders = false,
        ),
        pagingSourceFactory = {
            SyntheticLogPagingSource(totalItems = totalItems)
        },
    ).flow

    fun observeRecentEvents(limit: Int = 100): Flow<List<DeviceEventEntity>> =
        dao.observeRecentEvents(limit)

    /**
     * Performs an FTS4 prefix query against `device_events_fts`. Blank queries emit an empty list.
     */
    fun searchEventsFts(query: String): Flow<List<DeviceEventEntity>> {
        val sanitized = sanitizeFtsQuery(query) ?: return flowOf(emptyList())
        return dao.searchEventsFts(sanitized)
    }

    fun observeDomainCounts(): Flow<List<DomainEventCount>> = dao.countByDomain()

    suspend fun logEvent(
        domain: String,
        eventType: String,
        payloadJson: String,
        severity: Severity = Severity.INFO,
    ): Result<Long> = runCatching {
        dao.insertEvent(
            DeviceEventEntity(
                domain = domain,
                eventType = eventType,
                payloadJson = payloadJson,
                severity = severity,
            ),
        )
    }

    suspend fun pruneOlderThan(cutoffMs: Long): Result<Int> = runCatching {
        dao.deleteOlderThan(cutoffMs)
    }

    private fun sanitizeFtsQuery(raw: String): String? {
        val tokens = raw
            .trim()
            .split(Regex("\\s+"))
            .map { token -> token.replace(Regex("[^A-Za-z0-9_]"), "") }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        return tokens.joinToString(separator = " ") { "$it*" }
    }

    companion object {
        const val DEFAULT_PAGE_SIZE = 25
        const val DEFAULT_SYNTHETIC_TOTAL = 1_000
    }
}

/**
 * In-memory [PagingSource] generating deterministic synthetic telemetry log entries.
 */
class SyntheticLogPagingSource(
    private val totalItems: Int = TelemetryPagingRepository.DEFAULT_SYNTHETIC_TOTAL,
) : PagingSource<Int, String>() {

    override fun getRefreshKey(state: PagingState<Int, String>): Int? {
        val anchorPosition = state.anchorPosition ?: return null
        val closestPage = state.closestPageToPosition(anchorPosition)
        return closestPage?.prevKey?.plus(1) ?: closestPage?.nextKey?.minus(1)
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, String> {
        val pageIndex = params.key ?: 0
        if (pageIndex < 0 || totalItems <= 0) {
            return LoadResult.Page(data = emptyList(), prevKey = null, nextKey = null)
        }

        val pageSize = params.loadSize.coerceAtLeast(1)
        val startIndex = pageIndex * pageSize
        if (startIndex >= totalItems) {
            return LoadResult.Page(
                data = emptyList(),
                prevKey = if (pageIndex > 0) pageIndex - 1 else null,
                nextKey = null,
            )
        }

        val endExclusive = (startIndex + pageSize).coerceAtMost(totalItems)
        val items = (startIndex until endExclusive).map { index ->
            val domain = SYNTHETIC_DOMAINS[index % SYNTHETIC_DOMAINS.size]
            val severity = Severity.entries[index % Severity.entries.size]
            "Log #${(index + 1).toString().padStart(4, '0')} [$severity] domain=$domain seq=$index"
        }

        return LoadResult.Page(
            data = items,
            prevKey = if (pageIndex > 0) pageIndex - 1 else null,
            nextKey = if (endExclusive < totalItems) pageIndex + 1 else null,
        )
    }

    private companion object {
        val SYNTHETIC_DOMAINS = listOf("system", "connectivity", "sensors", "security", "media")
    }
}
