package com.example.droidsample.ui.persistence

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.paging.PagingSource
import com.example.droidsample.persistence.DeviceEventDao
import com.example.droidsample.persistence.DeviceEventEntity
import com.example.droidsample.persistence.SyntheticLogPagingSource
import com.example.droidsample.persistence.TelemetryPagingRepository
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Paging source modes selectable in the Paging Logs tab.
 */
private enum class PagingSourceMode(val label: String) {
    /** Room DAO PagingSource backed by DeviceEventEntity. */
    ROOM_EVENTS("Room Events"),

    /** In-memory synthetic log generator PagingSource. */
    SYNTHETIC_LOGS("SyntheticLogPagingSource"),
}

private val ROOM_DOMAIN_FILTERS = listOf("All", "system", "connectivity", "security", "sensors", "media")
private val PAGE_SIZE_OPTIONS = listOf(10, 25, 50)
private val SYNTHETIC_TOTAL_OPTIONS = listOf(100, 500, TelemetryPagingRepository.DEFAULT_SYNTHETIC_TOTAL)

/**
 * Interactive Paging 3 viewer supporting both Room-backed [DeviceEventEntity] pagination
 * and [SyntheticLogPagingSource] with configurable page sizes and explicit load-more controls.
 */
@Composable
internal fun PagingLogsTab(
    dao: DeviceEventDao,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val repository = remember(dao) { TelemetryPagingRepository(dao) }

    var mode by rememberSaveable { mutableStateOf(PagingSourceMode.SYNTHETIC_LOGS) }
    var selectedDomainFilter by rememberSaveable { mutableStateOf("All") }
    var pageSize by rememberSaveable { mutableIntStateOf(TelemetryPagingRepository.DEFAULT_PAGE_SIZE) }
    var syntheticTotal by rememberSaveable { mutableIntStateOf(TelemetryPagingRepository.DEFAULT_SYNTHETIC_TOTAL) }

    remember(repository, mode, selectedDomainFilter, pageSize, syntheticTotal) {
        when (mode) {
            PagingSourceMode.ROOM_EVENTS -> repository.pagedEventsByDomain(selectedDomainFilter.takeUnless { it == "All" }, pageSize)
            PagingSourceMode.SYNTHETIC_LOGS -> repository.pagedSyntheticLogs(syntheticTotal, pageSize)
        }
    }

    var roomItems by remember { mutableStateOf<List<DeviceEventEntity>>(emptyList()) }
    var syntheticItems by remember { mutableStateOf<List<String>>(emptyList()) }
    var activeRoomSource by remember { mutableStateOf<PagingSource<Int, DeviceEventEntity>?>(null) }
    var activeSyntheticSource by remember { mutableStateOf<SyntheticLogPagingSource?>(null) }
    var nextKey by remember { mutableStateOf<Int?>(null) }
    var pagesLoaded by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    suspend fun <T : Any> executeLoad(
        source: PagingSource<Int, T>,
        isRefresh: Boolean,
        params: PagingSource.LoadParams<Int>,
        onPage: (List<T>) -> Unit,
    ): Boolean {
        return when (val result = withContext(Dispatchers.IO) { source.load(params) }) {
            is PagingSource.LoadResult.Page -> {
                onPage(result.data)
                nextKey = result.nextKey
                pagesLoaded = if (isRefresh) 1 else pagesLoaded + 1
                false
            }
            is PagingSource.LoadResult.Error -> {
                errorMessage = result.throwable.message ?: "Failed to load page"
                false
            }
            is PagingSource.LoadResult.Invalid -> {
                if (isRefresh) {
                    errorMessage = "PagingSource invalidated; tap Refresh to reload"
                    false
                } else {
                    true
                }
            }
        }
    }

    suspend fun loadPage(isRefresh: Boolean) {
        val appendKey = if (isRefresh) null else (nextKey ?: return)
        if (!isRefresh && isLoading) return
        isLoading = true
        errorMessage = null
        val params: PagingSource.LoadParams<Int> = if (isRefresh) {
            PagingSource.LoadParams.Refresh(key = null, loadSize = pageSize, placeholdersEnabled = false)
        } else {
            PagingSource.LoadParams.Append(key = appendKey!!, loadSize = pageSize, placeholdersEnabled = false)
        }

        val shouldRetryRefresh = when (mode) {
            PagingSourceMode.ROOM_EVENTS -> {
                val source = if (isRefresh) {
                    (if (selectedDomainFilter == "All") dao.pagingSourceAll() else dao.pagingSourceByDomain(selectedDomainFilter))
                        .also { activeRoomSource = it; activeSyntheticSource = null }
                } else {
                    activeRoomSource
                }
                if (source == null) false else executeLoad(source, isRefresh, params) { data ->
                    if (isRefresh) {
                        roomItems = data
                        syntheticItems = emptyList()
                    } else {
                        val existingIds = roomItems.mapTo(HashSet()) { it.id }
                        roomItems = roomItems + data.filter { it.id !in existingIds }
                    }
                }
            }
            PagingSourceMode.SYNTHETIC_LOGS -> {
                val source = if (isRefresh) {
                    SyntheticLogPagingSource(totalItems = syntheticTotal).also { activeSyntheticSource = it; activeRoomSource = null }
                } else {
                    activeSyntheticSource
                }
                if (source == null) false else executeLoad(source, isRefresh, params) { data ->
                    if (isRefresh) {
                        syntheticItems = data
                        roomItems = emptyList()
                    } else {
                        syntheticItems = syntheticItems + data
                    }
                }
            }
        }
        isLoading = false
        if (shouldRetryRefresh) loadPage(isRefresh = true)
    }

    LaunchedEffect(mode, selectedDomainFilter, pageSize, syntheticTotal) { loadPage(isRefresh = true) }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(title = "Paging 3 Source Configuration") {
                LabChipSelector(PagingSourceMode.entries, mode, { mode = it }, { it.label })
                if (mode == PagingSourceMode.ROOM_EVENTS) {
                    Text("Domain Filter", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LabChipSelector(ROOM_DOMAIN_FILTERS, selectedDomainFilter, { selectedDomainFilter = it }, { it })
                } else {
                    Text("Synthetic Dataset Size", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LabChipSelector(SYNTHETIC_TOTAL_OPTIONS, syntheticTotal, { syntheticTotal = it }, { "$it items" })
                }
                Text("Page Size", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LabChipSelector(PAGE_SIZE_OPTIONS, pageSize, { pageSize = it }, { "$it / page" })
            }
        }

        item {
            val loadedCount = if (mode == PagingSourceMode.ROOM_EVENTS) roomItems.size else syntheticItems.size
            LabSectionCard(
                title = "Pagination Telemetry",
                headerAction = { if (isLoading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) },
            ) {
                LabMetricGrid(
                    metrics = listOf(
                        LabMetric("Loaded", loadedCount.toString(), tone = LabTone.PRIMARY),
                        LabMetric("Pages", pagesLoaded.toString(), tone = LabTone.INFO),
                        LabMetric("Next Key", nextKey?.toString() ?: "End", tone = if (nextKey != null) LabTone.SUCCESS else LabTone.NEUTRAL),
                    ),
                    columns = 3,
                )
                errorMessage?.let { LabBanner(message = it, tone = LabTone.ERROR) }
                LabActionRow(
                    listOf(
                        LabAction("Refresh", { scope.launch { loadPage(isRefresh = true) }; Unit }, Icons.Filled.Refresh, LabActionStyle.OUTLINED, !isLoading),
                        LabAction(if (nextKey != null) "Load More (Page $nextKey)" else "All Loaded", { scope.launch { loadPage(isRefresh = false) }; Unit }, Icons.Filled.Download, enabled = !isLoading && nextKey != null),
                    ),
                )
            }
        }

        when (mode) {
            PagingSourceMode.ROOM_EVENTS -> {
                if (roomItems.isEmpty() && !isLoading) {
                    item { LabEmptyState(Icons.Filled.Storage, "No Room events match the current filter", "Insert events in the Room & FTS4 tab or change the domain filter.") }
                } else {
                    items(roomItems, key = { it.id }) { event -> DeviceEventRowCard(event = event) }
                }
            }
            PagingSourceMode.SYNTHETIC_LOGS -> {
                items(syntheticItems) { line ->
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Text(line, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
            }
        }

        if (nextKey != null) {
            item {
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { scope.launch { loadPage(isRefresh = false) } }, enabled = !isLoading) { Text("Load Next $pageSize Items") }
                }
            }
        }
    }
}
