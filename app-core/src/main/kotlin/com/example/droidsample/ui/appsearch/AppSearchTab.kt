package com.example.droidsample.ui.appsearch

import android.os.Build
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.appsearch.AppSearchAiManager
import com.example.droidsample.appsearch.AppSearchStorageSnapshot
import com.example.droidsample.appsearch.GroupingOption
import com.example.droidsample.appsearch.IndexedNoteItem
import com.example.droidsample.appsearch.RankingStrategyOption
import com.example.droidsample.appsearch.SortOrderOption
import com.example.droidsample.appsearch.TermMatchOption
import kotlinx.coroutines.launch

/**
 * Interactive AppSearch Lab tab demonstrating `AppSearchSession`, `AppSearchSchema`,
 * `GenericDocument` indexing, `SearchSpec` options, suggestions, usage reporting, and deletion.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppSearchTab(
    manager: AppSearchAiManager,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val isSupported = remember { manager.isAppSearchSupported() }

    var sessionStatus by remember {
        mutableStateOf(
            if (isSupported) "Session not initialized" else "Requires Android 12 (API 31+)"
        )
    }
    var storageSnapshot by remember { mutableStateOf<AppSearchStorageSnapshot?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var termMatch by remember { mutableStateOf(TermMatchOption.PREFIX) }
    var rankingStrategy by remember { mutableStateOf(RankingStrategyOption.RELEVANCE_SCORE) }
    var sortOrder by remember { mutableStateOf(SortOrderOption.DESCENDING) }
    var grouping by remember { mutableStateOf(GroupingOption.NONE) }
    var results by remember { mutableStateOf<List<IndexedNoteItem>>(emptyList()) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var showAddForm by remember { mutableStateOf(false) }
    var showConstants by remember { mutableStateOf(false) }

    var newTitle by remember { mutableStateOf("") }
    var newBody by remember { mutableStateOf("") }
    var newCategory by remember { mutableStateOf("custom") }

    val constantsCatalog = remember { manager.getSearchSpecConstantsCatalog() }

    suspend fun refreshStorageAndSearch() {
        manager.getStorageAndSchemaSnapshot().onSuccess { storageSnapshot = it }
        manager.searchNotes(
            query = searchQuery,
            termMatch = termMatch,
            rankingStrategy = rankingStrategy,
            order = sortOrder,
            grouping = grouping
        ).onSuccess { results = it }
    }

    LaunchedEffect(searchQuery, termMatch, rankingStrategy, sortOrder, grouping) {
        if (manager.isSessionActive()) {
            manager.searchNotes(
                query = searchQuery,
                termMatch = termMatch,
                rankingStrategy = rankingStrategy,
                order = sortOrder,
                grouping = grouping
            ).onSuccess { results = it }

            if (searchQuery.isNotBlank()) {
                manager.getSearchSuggestions(searchQuery).onSuccess { suggestions = it }
            } else {
                suggestions = emptyList()
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "AppSearch Session & Schema",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "API ${Build.VERSION.SDK_INT} • $sessionStatus",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = isSupported,
                            onClick = {
                                scope.launch {
                                    manager.initializeSession()
                                        .onSuccess { msg ->
                                            sessionStatus = msg
                                            refreshStorageAndSearch()
                                            onShowMessage(msg)
                                        }
                                        .onFailure { onShowMessage(it.message ?: "Init failed") }
                                }
                            }
                        ) {
                            Text("Init Session & Schema")
                        }
                        OutlinedButton(
                            enabled = isSupported,
                            onClick = {
                                scope.launch {
                                    manager.indexSampleNotes()
                                        .onSuccess { count ->
                                            refreshStorageAndSearch()
                                            onShowMessage("Indexed $count sample documents")
                                        }
                                        .onFailure { onShowMessage(it.message ?: "Index failed") }
                                }
                            }
                        ) {
                            Text("Index 5 Samples")
                        }
                        OutlinedButton(
                            enabled = isSupported,
                            onClick = { showAddForm = !showAddForm }
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(if (showAddForm) "Hide Form" else "Add Note")
                        }
                        IconButton(
                            enabled = isSupported,
                            onClick = {
                                scope.launch { refreshStorageAndSearch() }
                            }
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                        }
                    }
                }
            }
        }

        if (showAddForm) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Index Custom GenericDocument",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedTextField(
                            value = newTitle,
                            onValueChange = { newTitle = it },
                            label = { Text("Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newBody,
                            onValueChange = { newBody = it },
                            label = { Text("Body") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newCategory,
                            onValueChange = { newCategory = it },
                            label = { Text("Category") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Button(
                                enabled = newTitle.isNotBlank(),
                                onClick = {
                                    scope.launch {
                                        val id = "custom-${System.currentTimeMillis()}"
                                        manager.indexCustomNote(
                                            id = id,
                                            namespace = AppSearchAiManager.NAMESPACE_NOTES,
                                            title = newTitle.trim(),
                                            body = newBody.trim(),
                                            category = newCategory.trim().ifEmpty { "custom" },
                                            score = 75
                                        ).onSuccess {
                                            newTitle = ""
                                            newBody = ""
                                            showAddForm = false
                                            refreshStorageAndSearch()
                                            onShowMessage("Indexed $id")
                                        }.onFailure {
                                            onShowMessage(it.message ?: "Failed to index")
                                        }
                                    }
                                }
                            ) {
                                Text("Put Document")
                            }
                        }
                    }
                }
            }
        }

        storageSnapshot?.let { snap ->
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Storage & Namespaces",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Alive docs: ${snap.aliveDocumentsCount} • Namespaces: ${snap.aliveNamespacesCount} • Size: ${snap.sizeBytes} bytes",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Namespaces: ${snap.namespaces.joinToString(", ").ifEmpty { "none" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Schemas (v${snap.schemaVersion}): ${snap.schemaTypes.joinToString(", ").ifEmpty { "none" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Search indexed notes") },
                        placeholder = { Text("e.g. AppSearch, ranking, AI...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (suggestions.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            suggestions.forEach { suggestion ->
                                SuggestionChip(
                                    onClick = { searchQuery = suggestion },
                                    label = { Text(suggestion) }
                                )
                            }
                        }
                    }

                    Text(
                        text = "TermMatch",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TermMatchOption.entries.forEach { option ->
                            FilterChip(
                                selected = termMatch == option,
                                onClick = { termMatch = option },
                                label = { Text(option.label) }
                            )
                        }
                    }

                    Text(
                        text = "RankingStrategy",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RankingStrategyOption.entries.forEach { option ->
                            FilterChip(
                                selected = rankingStrategy == option,
                                onClick = { rankingStrategy = option },
                                label = { Text(option.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SortOrderOption.entries.forEach { option ->
                            FilterChip(
                                selected = sortOrder == option,
                                onClick = { sortOrder = option },
                                label = { Text(option.label) }
                            )
                        }
                        GroupingOption.entries.forEach { option ->
                            FilterChip(
                                selected = grouping == option,
                                onClick = { grouping = option },
                                label = { Text(option.label) }
                            )
                        }
                    }
                }
            }
        }

        if (results.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No documents matched. Initialize session and index sample notes to begin.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(results, key = { "${it.namespace}:${it.id}" }) { note ->
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = note.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        manager.reportNoteUsage(note.namespace, note.id)
                                            .onSuccess {
                                                refreshStorageAndSearch()
                                                onShowMessage("Reported usage for ${note.id}")
                                            }
                                            .onFailure { onShowMessage(it.message ?: "Usage failed") }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Star, contentDescription = "Report Usage")
                            }
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        manager.removeNote(note.namespace, note.id)
                                            .onSuccess {
                                                refreshStorageAndSearch()
                                                onShowMessage("Removed ${note.id}")
                                            }
                                            .onFailure { onShowMessage(it.message ?: "Remove failed") }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Note")
                            }
                        }
                        Text(
                            text = note.body,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (note.snippets.isNotEmpty()) {
                            HorizontalDivider()
                            note.snippets.forEach { snippet ->
                                Text(
                                    text = "Match • $snippet",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AssistChip(onClick = {}, label = { Text("ns: ${note.namespace}") })
                            AssistChip(onClick = {}, label = { Text("cat: ${note.category}") })
                            AssistChip(
                                onClick = {},
                                label = { Text("score=${note.score} sig=${"%.2f".format(note.rankingSignal)}") }
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SearchSpec Constants (${constantsCatalog.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = { showConstants = !showConstants }) {
                            Text(if (showConstants) "Hide" else "Inspect")
                        }
                    }
                    if (showConstants) {
                        Spacer(Modifier.height(6.dp))
                        constantsCatalog.forEach { (name, value) ->
                            Text(
                                text = "$name = $value",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }
    }
}
