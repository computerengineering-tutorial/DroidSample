package com.example.droidsample.ui.persistence

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.paging.PagingSource
import com.example.droidsample.persistence.DeviceEventDao
import com.example.droidsample.persistence.DeviceEventEntity
import com.example.droidsample.persistence.SyntheticLogPagingSource
import com.example.droidsample.persistence.TelemetryPagingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Paging source modes selectable in the Paging Logs tab.
 */
private enum class PagingSourceMode(val label: String) {
    ROOM_EVENTS("Room Events"),
    SYNTHETIC_LOGS("SyntheticLogPagingSource"),
}

private val ROOM_DOMAIN_FILTERS = listOf("All", "system", "connectivity", "security", "sensors", "media")
private val PAGE_SIZE_OPTIONS = listOf(10, 25, 50)
private val SYNTHETIC_TOTAL_OPTIONS = listOf(100, 500, TelemetryPagingRepository.DEFAULT_SYNTHETIC_TOTAL)

/**
 * Interactive Paging 3 viewer supporting both Room-backed [DeviceEventEntity] pagination
 * and [SyntheticLogPagingSource] with configurable page sizes and explicit load-more controls.
 */
@OptIn(ExperimentalLayoutApi::class)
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

    val activePagerFlow = remember(repository, mode, selectedDomainFilter, pageSize, syntheticTotal) {
        when (mode) {
            PagingSourceMode.ROOM_EVENTS -> repository.pagedEventsByDomain(
                domain = selectedDomainFilter.takeUnless { it == "All" },
                pageSize = pageSize,
            )
            PagingSourceMode.SYNTHETIC_LOGS -> repository.pagedSyntheticLogs(
                totalItems = syntheticTotal,
                pageSize = pageSize,
            )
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

    suspend fun refresh() {
        isLoading = true
        errorMessage = null
        when (mode) {
            PagingSourceMode.ROOM_EVENTS -> {
                val source = if (selectedDomainFilter == "All") {
                    dao.pagingSourceAll()
                } else {
                    dao.pagingSourceByDomain(selectedDomainFilter)
                }
                activeRoomSource = source
                activeSyntheticSource = null
                val result = withContext(Dispatchers.IO) {
                    source.load(
                        PagingSource.LoadParams.Refresh(
                            key = null,
                            loadSize = pageSize,
                            placeholdersEnabled = false,
                        ),
                    )
                }
                when (result) {
                    is PagingSource.LoadResult.Page -> {
                        roomItems = result.data
                        syntheticItems = emptyList()
                        nextKey = result.nextKey
                        pagesLoaded = 1
                    }
                    is PagingSource.LoadResult.Error -> {
                        errorMessage = result.throwable.message ?: "Failed to load Room page"
                    }
                    is PagingSource.LoadResult.Invalid -> {
                        errorMessage = "PagingSource invalidated; tap Refresh to reload"
                    }
                }
            }
            PagingSourceMode.SYNTHETIC_LOGS -> {
                val source = SyntheticLogPagingSource(totalItems = syntheticTotal)
                activeSyntheticSource = source
                activeRoomSource = null
                val result = withContext(Dispatchers.IO) {
                    source.load(
                        PagingSource.LoadParams.Refresh(
                            key = null,
                            loadSize = pageSize,
                            placeholdersEnabled = false,
                        ),
                    )
                }
                when (result) {
                    is PagingSource.LoadResult.Page -> {
                        syntheticItems = result.data
                        roomItems = emptyList()
                        nextKey = result.nextKey
                        pagesLoaded = 1
                    }
                    is PagingSource.LoadResult.Error -> {
                        errorMessage = result.throwable.message ?: "Failed to load synthetic page"
                    }
                    is PagingSource.LoadResult.Invalid -> {
                        errorMessage = "Synthetic PagingSource invalidated"
                    }
                }
            }
        }
        isLoading = false
    }

    suspend fun loadMore() {
        val appendKey = nextKey ?: return
        if (isLoading) return
        isLoading = true
        errorMessage = null

        when (mode) {
            PagingSourceMode.ROOM_EVENTS -> {
                val source = activeRoomSource ?: run {
                    isLoading = false
                    return
                }
                val result = withContext(Dispatchers.IO) {
                    source.load(
                        PagingSource.LoadParams.Append(
                            key = appendKey,
                            loadSize = pageSize,
                            placeholdersEnabled = false,
                        ),
                    )
                }
                when (result) {
                    is PagingSource.LoadResult.Page -> {
                        val existingIds = roomItems.mapTo(HashSet()) { it.id }
                        roomItems = roomItems + result.data.filter { it.id !in existingIds }
                        nextKey = result.nextKey
                        pagesLoaded++
                    }
                    is PagingSource.LoadResult.Error -> {
                        errorMessage = result.throwable.message ?: "Failed to append Room page"
                    }
                    is PagingSource.LoadResult.Invalid -> {
                        // Room table changed; refresh seamlessly from page 0.
                        isLoading = false
                        refresh()
                        return
                    }
                }
            }
            PagingSourceMode.SYNTHETIC_LOGS -> {
                val source = activeSyntheticSource ?: run {
                    isLoading = false
                    return
                }
                val result = withContext(Dispatchers.IO) {
                    source.load(
                        PagingSource.LoadParams.Append(
                            key = appendKey,
                            loadSize = pageSize,
                            placeholdersEnabled = false,
                        ),
                    )
                }
                when (result) {
                    is PagingSource.LoadResult.Page -> {
                        syntheticItems = syntheticItems + result.data
                        nextKey = result.nextKey
                        pagesLoaded++
                    }
                    is PagingSource.LoadResult.Error -> {
                        errorMessage = result.throwable.message ?: "Failed to append synthetic page"
                    }
                    is PagingSource.LoadResult.Invalid -> {
                        isLoading = false
                        refresh()
                        return
                    }
                }
            }
        }
        isLoading = false
    }

    LaunchedEffect(mode, selectedDomainFilter, pageSize, syntheticTotal) {
        refresh()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Paging 3 Source Configuration",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        PagingSourceMode.entries.forEach { option ->
                            FilterChip(
                                selected = mode == option,
                                onClick = { mode = option },
                                label = { Text(option.label) },
                            )
                        }
                    }

                    if (mode == PagingSourceMode.ROOM_EVENTS) {
                        Text(
                            text = "Domain Filter",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            ROOM_DOMAIN_FILTERS.forEach { domain ->
                                FilterChip(
                                    selected = selectedDomainFilter == domain,
                                    onClick = { selectedDomainFilter = domain },
                                    label = { Text(domain) },
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Synthetic Dataset Size",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SYNTHETIC_TOTAL_OPTIONS.forEach { total ->
                                FilterChip(
                                    selected = syntheticTotal == total,
                                    onClick = { syntheticTotal = total },
                                    label = { Text("$total items") },
                                )
                            }
                        }
                    }

                    Text(
                        text = "Page Size",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        PAGE_SIZE_OPTIONS.forEach { size ->
                            FilterChip(
                                selected = pageSize == size,
                                onClick = { pageSize = size },
                                label = { Text("$size / page") },
                            )
                        }
                    }
                }
            }
        }

        item {
            val loadedCount = if (mode == PagingSourceMode.ROOM_EVENTS) {
                roomItems.size
            } else {
                syntheticItems.size
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Loaded: $loadedCount items • Pages: $pagesLoaded • nextKey: ${nextKey ?: "null (end)"}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                    errorMessage?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { scope.launch { refresh() } },
                            enabled = !isLoading,
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null)
                            Spacer(Modifier.padding(horizontal = 4.dp))
                            Text("Refresh")
                        }
                        Button(
                            onClick = { scope.launch { loadMore() } },
                            enabled = !isLoading && nextKey != null,
                            modifier = Modifier.weight(1f),
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(Icons.Filled.Download, contentDescription = null)
                            }
                            Spacer(Modifier.padding(horizontal = 4.dp))
                            Text(if (nextKey != null) "Load More (Page $nextKey)" else "All Loaded")
                        }
                    }
                }
            }
        }

        when (mode) {
            PagingSourceMode.ROOM_EVENTS -> {
                if (roomItems.isEmpty() && !isLoading) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            ),
                        ) {
                            Text(
                                text = "No Room events match the current filter.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    items(roomItems, key = { it.id }) { event ->
                        DeviceEventRowCard(event = event)
                    }
                }
            }
            PagingSourceMode.SYNTHETIC_LOGS -> {
                items(syntheticItems) { line ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ) {
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }

        if (nextKey != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { scope.launch { loadMore() } },
                        enabled = !isLoading,
                    ) {
                        Text("Load Next $pageSize Items")
                    }
                }
            }
        }
    }
}
