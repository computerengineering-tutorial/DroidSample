package com.example.droidsample.ui.appsearch

import android.os.Build
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.droidsample.appsearch.AdvancedSearchSnapshot
import com.example.droidsample.appsearch.AppSearchAiManager
import com.example.droidsample.appsearch.AppSearchStorageSnapshot
import com.example.droidsample.appsearch.BlobLabSnapshot
import com.example.droidsample.appsearch.GroupingOption
import com.example.droidsample.appsearch.IndexedNoteItem
import com.example.droidsample.appsearch.RankingStrategyOption
import com.example.droidsample.appsearch.SchemaLabSnapshot
import com.example.droidsample.appsearch.SortOrderOption
import com.example.droidsample.appsearch.TermMatchOption
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.launch

/**
 * Interactive AppSearch Lab tab demonstrating `AppSearchSession`, `AppSearchSchema`,
 * `GenericDocument` indexing, `SearchSpec` options, suggestions, usage reporting, and deletion.
 */
@Composable
fun AppSearchTab(
    manager: AppSearchAiManager,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val isSupported = remember { manager.isAppSearchSupported() }
    var sessionStatus by remember { mutableStateOf(if (isSupported) "Session not initialized" else "Requires Android 12 (API 31+)") }
    var storageSnapshot by remember { mutableStateOf<AppSearchStorageSnapshot?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var termMatch by remember { mutableStateOf(TermMatchOption.PREFIX) }
    var rankingStrategy by remember { mutableStateOf(RankingStrategyOption.RELEVANCE_SCORE) }
    var sortOrder by remember { mutableStateOf(SortOrderOption.DESCENDING) }
    var grouping by remember { mutableStateOf(GroupingOption.NONE) }
    var results by remember { mutableStateOf<List<IndexedNoteItem>>(emptyList()) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var showAddForm by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var newBody by remember { mutableStateOf("") }
    var newCategory by remember { mutableStateOf("custom") }
    val constantsCatalog = remember { manager.getSearchSpecConstantsCatalog() }
    var advancedSearchSnap by remember { mutableStateOf<AdvancedSearchSnapshot?>(null) }
    var schemaLabSnap by remember { mutableStateOf<SchemaLabSnapshot?>(null) }
    var blobLabSnap by remember { mutableStateOf<BlobLabSnapshot?>(null) }
    var diagnosticLogText by remember { mutableStateOf<String?>(null) }
    var observerLogs by remember { mutableStateOf<List<String>>(emptyList()) }
    var blobPayload by remember { mutableStateOf("DroidSample API 36 AppSearchBlobHandle payload") }
    var propertyPathInput by remember { mutableStateOf("notes[0].author.email") }

    suspend fun refreshStorageAndSearch() {
        manager.getStorageAndSchemaSnapshot().onSuccess { storageSnapshot = it }
        manager.searchNotes(query = searchQuery, termMatch = termMatch, rankingStrategy = rankingStrategy, order = sortOrder, grouping = grouping)
            .onSuccess { results = it }
    }

    LaunchedEffect(searchQuery, termMatch, rankingStrategy, sortOrder, grouping) {
        if (manager.isSessionActive()) {
            manager.searchNotes(query = searchQuery, termMatch = termMatch, rankingStrategy = rankingStrategy, order = sortOrder, grouping = grouping)
                .onSuccess { results = it }
            suggestions = if (searchQuery.isNotBlank()) {
                manager.getSearchSuggestions(searchQuery).getOrDefault(emptyList())
            } else emptyList()
        }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "AppSearch Telemetry",
                icon = Icons.Default.Search,
                metrics = listOf(
                    LabMetric("Android SDK", "API ${Build.VERSION.SDK_INT}", Icons.Default.Memory, if (isSupported) LabTone.INFO else LabTone.WARNING),
                    LabMetric("Session", if (manager.isSessionActive()) "Active" else "Idle", Icons.Default.Storage, if (manager.isSessionActive()) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("Alive Docs", (storageSnapshot?.aliveDocumentsCount ?: 0).toString(), Icons.Default.Description, LabTone.PRIMARY),
                    LabMetric("Storage", LabFormatters.formatBytes(storageSnapshot?.sizeBytes ?: 0L), Icons.Default.Folder, LabTone.NEUTRAL),
                ),
            )
        }

        item {
            LabSectionCard(
                title = "AppSearch Session & Schema",
                headerAction = {
                    IconButton(enabled = isSupported, onClick = { scope.launch { refreshStorageAndSearch() } }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                },
            ) {
                LabBanner(
                    message = sessionStatus,
                    title = "Session Status",
                    tone = if (!isSupported) LabTone.WARNING else if (manager.isSessionActive()) LabTone.SUCCESS else LabTone.INFO,
                )
                LabActionRow(
                    listOf(
                        LabAction("Init Session & Schema", {
                            scope.launch {
                                manager.initializeSession()
                                    .onSuccess { msg -> sessionStatus = msg; refreshStorageAndSearch(); onShowMessage(msg) }
                                    .onFailure { onShowMessage(it.message ?: "Init failed") }
                            }
                        }, enabled = isSupported),
                        LabAction("Index 5 Samples", {
                            scope.launch {
                                manager.indexSampleNotes()
                                    .onSuccess { count -> refreshStorageAndSearch(); onShowMessage("Indexed $count sample documents") }
                                    .onFailure { onShowMessage(it.message ?: "Index failed") }
                            }
                        }, style = LabActionStyle.OUTLINED, enabled = isSupported),
                        LabAction(if (showAddForm) "Hide Form" else "Add Note", { showAddForm = !showAddForm }, Icons.Default.Add, LabActionStyle.OUTLINED, isSupported),
                    ),
                )
            }
        }

        if (showAddForm) {
            item {
                LabSectionCard(title = "Index Custom GenericDocument") {
                    LabTextField(newTitle, { newTitle = it }, "Title")
                    LabTextField(newBody, { newBody = it }, "Body", singleLine = false)
                    LabTextField(newCategory, { newCategory = it }, "Category")
                    Button(
                        enabled = newTitle.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            scope.launch {
                                val id = "custom-${System.currentTimeMillis()}"
                                manager.indexCustomNote(
                                    id = id,
                                    namespace = AppSearchAiManager.NAMESPACE_NOTES,
                                    title = newTitle.trim(),
                                    body = newBody.trim(),
                                    category = newCategory.trim().ifEmpty { "custom" },
                                    score = 75,
                                ).onSuccess {
                                    newTitle = ""; newBody = ""; showAddForm = false
                                    refreshStorageAndSearch(); onShowMessage("Indexed $id")
                                }.onFailure { onShowMessage(it.message ?: "Failed to index") }
                            }
                        },
                    ) { Text("Put Document") }
                }
            }
        }

        storageSnapshot?.let { snap ->
            item {
                LabInfoSection(
                    "Storage & Namespaces",
                    "Alive Docs" to snap.aliveDocumentsCount.toString(),
                    "Namespaces (${snap.aliveNamespacesCount})" to snap.namespaces.joinToString(", ").ifEmpty { "none" },
                    "Size" to LabFormatters.formatBytes(snap.sizeBytes),
                    "Schemas (v${snap.schemaVersion})" to snap.schemaTypes.joinToString(", ").ifEmpty { "none" },
                    "Blobs (API 36)" to "${snap.blobsCount} (${LabFormatters.formatBytes(snap.blobsSizeBytes)})",
                    monospace = true,
                )
            }
        }

        item {
            LabSectionCard(title = "Search & Spec Options", icon = Icons.Default.Search) {
                LabTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = "Search indexed notes",
                    placeholder = "e.g. AppSearch, ranking, AI...",
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Default.Clear, contentDescription = "Clear") }
                        }
                    },
                )
                if (suggestions.isNotEmpty()) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        suggestions.forEach { s -> SuggestionChip(onClick = { searchQuery = s }, label = { Text(s) }) }
                    }
                }
                Text("TermMatch", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                LabChipSelector(TermMatchOption.entries, termMatch, { termMatch = it }, { it.label })
                Text("RankingStrategy", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                LabChipSelector(RankingStrategyOption.entries, rankingStrategy, { rankingStrategy = it }, { it.label }, scrollable = true)
                LabChipSelector(SortOrderOption.entries, sortOrder, { sortOrder = it }, { it.label }, scrollable = true)
                LabChipSelector(GroupingOption.entries, grouping, { grouping = it }, { it.label }, scrollable = true)
            }
        }

        if (results.isEmpty()) {
            item { LabEmptyState(Icons.Default.Search, "No Documents Matched", "Initialize session and index sample notes to begin.") }
        } else {
            items(results, key = { "${it.namespace}:${it.id}" }) { note ->
                IndexedNoteCard(
                    note = note,
                    onInspectById = {
                        scope.launch {
                            manager.getNoteById(note.namespace, note.id)
                                .onSuccess { doc -> onShowMessage(if (doc != null) "Fetched by ID: ${doc.id} (${doc.title})" else "Note ${note.id} not found") }
                                .onFailure { onShowMessage(it.message ?: "Lookup failed") }
                        }
                    },
                    onReportUsage = {
                        scope.launch {
                            manager.reportNoteUsage(note.namespace, note.id)
                                .onSuccess { refreshStorageAndSearch(); onShowMessage("Reported usage for ${note.id}") }
                                .onFailure { onShowMessage(it.message ?: "Usage failed") }
                        }
                    },
                    onDelete = {
                        scope.launch {
                            manager.removeNote(note.namespace, note.id)
                                .onSuccess { refreshStorageAndSearch(); onShowMessage("Removed ${note.id}") }
                                .onFailure { onShowMessage(it.message ?: "Remove failed") }
                        }
                    },
                )
            }
        }

        item {
            LabSectionCard(title = "Advanced SearchSpec, Embeddings & Joins", icon = Icons.Default.Tune) {
                LabTextField(
                    value = propertyPathInput,
                    onValueChange = { propertyPathInput = it },
                    label = "PropertyPath (API 33+)",
                    monospace = true,
                )
                LabActionRow(
                    listOf(
                        LabAction("Run Advanced Search", {
                            scope.launch {
                                manager.runAdvancedSearchProbe(searchQuery)
                                    .onSuccess { advancedSearchSnap = it; onShowMessage("Advanced search matched ${it.resultCount}") }
                                    .onFailure { onShowMessage(it.message ?: "Advanced search failed") }
                            }
                        }, enabled = isSupported),
                        LabAction("Typed GenericDoc", {
                            manager.inspectGenericDocumentTypedProperties()
                                .onSuccess { diagnosticLogText = it; onShowMessage("Inspected GenericDocument") }
                                .onFailure { onShowMessage(it.message ?: "Inspection failed") }
                        }, style = LabActionStyle.OUTLINED, enabled = isSupported),
                        LabAction("Exceptions & Suggestions", {
                            diagnosticLogText = manager.inspectExceptionsAndSuggestionSpec(searchQuery)
                            onShowMessage("Inspected AppSearchException & SuggestionSpec")
                        }, style = LabActionStyle.OUTLINED, enabled = isSupported),
                        LabAction("Clear Spec & PropertyPath", {
                            diagnosticLogText = manager.inspectSearchSpecClearAndPropertyPath(propertyPathInput)
                            onShowMessage("Inspected SearchSpec.Builder.clear* & PropertyPath")
                        }, style = LabActionStyle.TONAL, enabled = isSupported),
                    ),
                )
                advancedSearchSnap?.let { snap ->
                    LabKeyValueList(
                        "Query" to snap.query.ifEmpty { "<empty>" },
                        "Matched Results" to snap.resultCount.toString(),
                        "Ranking Expr" to snap.advancedRankingExpr,
                        "Embedding Metric" to snap.embeddingMetricType.toString(),
                        "Join Child Expr" to snap.joinChildExpr,
                        "Log Tag" to snap.searchSourceLogTag,
                        monospace = true,
                    )
                    LabCodeBlock(text = snap.specSummary, title = "SearchSpec & SearchResult Inspection")
                }
                diagnosticLogText?.let { LabCodeBlock(text = it, title = "GenericDocument / Exception / SuggestionSpec") }
            }
        }

        item {
            LabSectionCard(title = "Schema Migration, Visibility & Enterprise", icon = Icons.Default.Security) {
                LabActionRow(
                    listOf(
                        LabAction("Migrate & Set Visibility", {
                            scope.launch {
                                manager.runSchemaMigrationAndVisibilityLab()
                                    .onSuccess { schemaLabSnap = it; refreshStorageAndSearch(); onShowMessage("Schema v${it.schemaVersion} applied") }
                                    .onFailure { onShowMessage(it.message ?: "Schema lab failed") }
                            }
                        }, enabled = isSupported),
                        LabAction("Enterprise Session (35+)", {
                            scope.launch {
                                manager.probeEnterpriseGlobalSearchSession()
                                    .onSuccess { diagnosticLogText = it; onShowMessage(it) }
                                    .onFailure { onShowMessage(it.message ?: "Enterprise probe failed") }
                            }
                        }, style = LabActionStyle.OUTLINED, enabled = isSupported),
                        LabAction("Response Builders", {
                            diagnosticLogText = manager.inspectSchemaResponseBuilders()
                            onShowMessage("Inspected SetSchemaResponse & GetSchemaResponse builders")
                        }, style = LabActionStyle.TONAL, enabled = isSupported),
                    ),
                )
                schemaLabSnap?.let { snap ->
                    LabKeyValueList(
                        "Schema Version" to snap.schemaVersion.toString(),
                        "Schema Types" to snap.schemaTypes.joinToString(", "),
                        "Migrators" to snap.migratorsCount.toString(),
                        "Hidden From System" to snap.hiddenFromSystemCount.toString(),
                        monospace = true,
                    )
                    LabCodeBlock(text = snap.visibilitySummary, title = "SetSchemaRequest & GetSchemaResponse")
                }
            }
        }

        item {
            LabSectionCard(title = "Blob Handle Lifecycle (API 36)", icon = Icons.Default.Storage) {
                LabTextField(blobPayload, { blobPayload = it }, "Blob UTF-8 Payload")
                LabActionRow(
                    listOf(
                        LabAction("Write, Commit & Read Blob", {
                            scope.launch {
                                manager.runBlobLifecycleLab(blobPayload)
                                    .onSuccess { blobLabSnap = it; refreshStorageAndSearch(); onShowMessage(it.status) }
                                    .onFailure { onShowMessage(it.message ?: "Blob lab failed") }
                            }
                        }, enabled = isSupported),
                    ),
                )
                blobLabSnap?.let { snap ->
                    LabKeyValueList(
                        "Status" to snap.status,
                        "Namespace" to snap.namespace,
                        "SHA-256" to snap.sha256Hex,
                        "Written Bytes" to snap.writtenBytes.toString(),
                        "Read Back" to snap.readBackText,
                        monospace = true,
                    )
                }
            }
        }

        item {
            LabSectionCard(title = "Live ObserverCallback Log (API 33+)", icon = Icons.Default.Visibility) {
                LabActionRow(
                    listOf(
                        LabAction("Register Observer", {
                            manager.registerDocumentObserver { event ->
                                observerLogs = (listOf(event) + observerLogs).take(50)
                            }
                                .onSuccess { observerLogs = (listOf(it) + observerLogs).take(50); onShowMessage(it) }
                                .onFailure { onShowMessage(it.message ?: "Observer failed") }
                        }, enabled = isSupported),
                        LabAction("Unregister", {
                            manager.unregisterDocumentObserver()
                                .onSuccess { observerLogs = (listOf(it) + observerLogs).take(50); onShowMessage(it) }
                                .onFailure { onShowMessage(it.message ?: "Unregister failed") }
                        }, style = LabActionStyle.OUTLINED, enabled = isSupported),
                    ),
                )
                LabLogConsole(
                    title = "Observer Events",
                    logs = observerLogs,
                    onClear = { observerLogs = emptyList() },
                    emptyMessage = "Register observer and index/delete notes to see DocumentChangeInfo & SchemaChangeInfo events.",
                )
            }
        }

        item {
            LabCollapsibleSection(title = "SearchSpec Constants (${constantsCatalog.size})") {
                LabCodeBlock(text = constantsCatalog.joinToString("\n") { (name, value) -> "$name = $value" })
            }
        }
    }
}

/** Card rendering an [IndexedNoteItem] search result with snippet highlights, usage reporting, and delete actions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IndexedNoteCard(note: IndexedNoteItem, onInspectById: () -> Unit, onReportUsage: () -> Unit, onDelete: () -> Unit) {
    LabSectionCard(
        title = note.title,
        headerAction = {
            Row {
                IconButton(onClick = onInspectById) { Icon(Icons.Default.Info, contentDescription = "Fetch by ID") }
                IconButton(onClick = onReportUsage) { Icon(Icons.Default.Star, contentDescription = "Report Usage") }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Delete Note") }
            }
        },
    ) {
        Text(note.body, style = MaterialTheme.typography.bodyMedium)
        if (note.snippets.isNotEmpty()) {
            HorizontalDivider()
            note.snippets.forEach { Text("Match • $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LabStatusBadge("ns: ${note.namespace}", tone = LabTone.NEUTRAL)
            LabStatusBadge("cat: ${note.category}", tone = LabTone.INFO)
            LabStatusBadge("score=${note.score} sig=${"%.2f".format(note.rankingSignal)}", tone = LabTone.PRIMARY)
        }
    }
}
