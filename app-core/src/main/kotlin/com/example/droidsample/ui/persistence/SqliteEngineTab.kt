package com.example.droidsample.ui.persistence

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.droidsample.persistence.AtomicFileAndProtoLab
import com.example.droidsample.persistence.AtomicFileSnapshot
import com.example.droidsample.persistence.OverlayEntrySnapshot
import com.example.droidsample.persistence.ProtoStreamSnapshot
import com.example.droidsample.persistence.ResourcesOverlayInspector
import com.example.droidsample.persistence.ResourcesOverlaySnapshot
import com.example.droidsample.persistence.SqliteCursorInspection
import com.example.droidsample.persistence.SqliteEngineLab
import com.example.droidsample.persistence.SqliteExplainResult
import com.example.droidsample.persistence.SqliteInMemoryProbeResult
import com.example.droidsample.persistence.SqlitePerConnectionSqlResult
import com.example.droidsample.persistence.SqlitePragmaSnapshot
import com.example.droidsample.persistence.SqliteRawStatementResult
import com.example.droidsample.persistence.SqliteTransactionListenerResult
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.launch

/**
 * Interactive Phase 4 tab for exercising raw `android.database.sqlite.*` APIs (WAL toggle,
 * `SQLiteStatement` batch inserts, `PRAGMA` diagnostics, `SQLiteQueryBuilder`, `SQLiteCursor`,
 * `EXPLAIN QUERY PLAN`, and FTS4 search) alongside `ResourcesLoader` and `OverlayManager`.
 */
@Composable
internal fun SqliteEngineTab(
    sqliteLab: SqliteEngineLab,
    overlayInspector: ResourcesOverlayInspector,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current.applicationContext
    val atomicProtoLab = remember(context) { AtomicFileAndProtoLab(context) }

    var pragmaSnapshot by remember { mutableStateOf<SqlitePragmaSnapshot?>(null) }
    var cursorInspection by remember { mutableStateOf<SqliteCursorInspection?>(null) }
    var explainResult by remember { mutableStateOf<SqliteExplainResult?>(null) }
    var overlaySnapshot by remember { mutableStateOf(overlayInspector.inspect()) }
    var rawStatementResult by remember { mutableStateOf<SqliteRawStatementResult?>(null) }
    var inMemoryResult by remember { mutableStateOf<SqliteInMemoryProbeResult?>(null) }
    var txListenerResult by remember { mutableStateOf<SqliteTransactionListenerResult?>(null) }
    var perConnSqlResult by remember { mutableStateOf<SqlitePerConnectionSqlResult?>(null) }
    var atomicSnapshot by remember { mutableStateOf<AtomicFileSnapshot?>(null) }
    var protoSnapshot by remember { mutableStateOf<ProtoStreamSnapshot?>(null) }

    var tagFilter by rememberSaveable { mutableStateOf("") }
    var forwardOnlyWindow by rememberSaveable { mutableStateOf(true) }
    var ftsTerm by rememberSaveable { mutableStateOf("wal") }
    var atomicPayload by rememberSaveable { mutableStateOf("droidsample_atomic_v1") }

    val refreshDiagnostics: () -> Unit = {
        scope.launch {
            sqliteLab.readPragmaDiagnostics()
                .onSuccess { pragmaSnapshot = it }
                .onFailure { onShowMessage("PRAGMA read failed: ${it.message ?: "error"}") }
        }
    }

    LaunchedEffect(sqliteLab) {
        sqliteLab.readPragmaDiagnostics().onSuccess { pragmaSnapshot = it }
        sqliteLab.inspectWithQueryBuilder(tagFilter = null, forwardOnly = true).onSuccess { cursorInspection = it }
        sqliteLab.runExplainAndFtsSearch(ftsTerm).onSuccess { explainResult = it }
    }

    LabTabPage(modifier = modifier) {
        item {
            PragmaDiagnosticsSection(
                snapshot = pragmaSnapshot,
                onRefresh = refreshDiagnostics,
                onToggleWal = { enabled ->
                    scope.launch {
                        sqliteLab.setWalEnabled(enabled)
                            .onSuccess {
                                pragmaSnapshot = it
                                onShowMessage("WAL ${if (it.walEnabled) "enabled" else "disabled"} (${it.journalMode})")
                            }
                            .onFailure { onShowMessage("WAL toggle failed: ${it.message ?: "error"}") }
                    }
                },
                onInsertBatch = {
                    scope.launch {
                        sqliteLab.insertBatchWithStatement()
                            .onSuccess { count ->
                                onShowMessage("Inserted $count rows via SQLiteStatement")
                                refreshDiagnostics()
                            }
                            .onFailure { onShowMessage("Batch insert failed: ${it.message ?: "error"}") }
                    }
                },
                onClearTables = {
                    scope.launch {
                        sqliteLab.clearRawTables()
                            .onSuccess { deleted ->
                                onShowMessage("Cleared $deleted raw SQLite rows")
                                refreshDiagnostics()
                            }
                            .onFailure { onShowMessage("Clear failed: ${it.message ?: "error"}") }
                    }
                },
            )
        }

        item {
            QueryBuilderCursorSection(
                tagFilter = tagFilter,
                onTagFilterChange = { tagFilter = it },
                forwardOnly = forwardOnlyWindow,
                onForwardOnlyChange = { forwardOnlyWindow = it },
                inspection = cursorInspection,
                onRunQuery = {
                    scope.launch {
                        sqliteLab.inspectWithQueryBuilder(tagFilter = tagFilter, forwardOnly = forwardOnlyWindow)
                            .onSuccess { cursorInspection = it }
                            .onFailure { onShowMessage("QueryBuilder failed: ${it.message ?: "error"}") }
                    }
                },
            )
        }

        item {
            ExplainAndFtsSection(
                ftsTerm = ftsTerm,
                onFtsTermChange = { ftsTerm = it },
                result = explainResult,
                onRunExplain = {
                    scope.launch {
                        sqliteLab.runExplainAndFtsSearch(ftsTerm)
                            .onSuccess { explainResult = it }
                            .onFailure { onShowMessage("Explain/FTS failed: ${it.message ?: "error"}") }
                    }
                },
            )
        }

        item {
            ResourcesOverlaySection(
                snapshot = overlaySnapshot,
                onInspect = {
                    overlaySnapshot = overlayInspector.inspect()
                    onShowMessage(overlaySnapshot.statusMessage)
                },
                onAttachLoader = {
                    overlaySnapshot = overlayInspector.attachEmptyLoader()
                    onShowMessage(overlaySnapshot.statusMessage)
                },
                onDetachLoader = {
                    overlaySnapshot = overlayInspector.detachLoader()
                    onShowMessage(overlaySnapshot.statusMessage)
                },
            )
        }

        item {
            AdvancedSqliteEngineSection(
                rawStatementResult = rawStatementResult,
                inMemoryResult = inMemoryResult,
                txListenerResult = txListenerResult,
                perConnSqlResult = perConnSqlResult,
                onRunRawStatement = {
                    scope.launch {
                        sqliteLab.runRawStatementDemo()
                            .onSuccess {
                                rawStatementResult = it
                                onShowMessage(it.statusNote)
                                refreshDiagnostics()
                            }
                            .onFailure { onShowMessage("RawStatement failed: ${it.message ?: "error"}") }
                    }
                },
                onRunInMemoryProbe = {
                    scope.launch {
                        sqliteLab.runInMemoryDbProbe()
                            .onSuccess {
                                inMemoryResult = it
                                onShowMessage(it.statusNote)
                            }
                            .onFailure { onShowMessage("In-Memory probe failed: ${it.message ?: "error"}") }
                    }
                },
                onRunTxListeners = {
                    scope.launch {
                        sqliteLab.runTransactionListenerDemo()
                            .onSuccess {
                                txListenerResult = it
                                onShowMessage(it.statusNote)
                            }
                            .onFailure { onShowMessage("TxListener demo failed: ${it.message ?: "error"}") }
                    }
                },
                onRunPerConnSql = {
                    scope.launch {
                        sqliteLab.execPerConnectionSqlDemo()
                            .onSuccess {
                                perConnSqlResult = it
                                onShowMessage(it.statusNote)
                            }
                            .onFailure { onShowMessage("Per-Conn SQL failed: ${it.message ?: "error"}") }
                    }
                },
            )
        }

        item {
            AtomicFileAndProtoSection(
                payload = atomicPayload,
                onPayloadChange = { atomicPayload = it },
                atomicSnapshot = atomicSnapshot,
                protoSnapshot = protoSnapshot,
                onWriteAndRead = {
                    scope.launch {
                        atomicProtoLab.writeAndReadAtomic(atomicPayload)
                            .onSuccess {
                                atomicSnapshot = it
                                onShowMessage(it.statusNote)
                            }
                            .onFailure { onShowMessage("AtomicFile write failed: ${it.message ?: "error"}") }
                    }
                },
                onSimulateFailWrite = {
                    scope.launch {
                        atomicProtoLab.simulateFailedWrite("UNCOMMITTED_CORRUPT_DRAFT")
                            .onSuccess {
                                atomicSnapshot = it
                                onShowMessage(it.statusNote)
                            }
                            .onFailure { onShowMessage("AtomicFile failWrite failed: ${it.message ?: "error"}") }
                    }
                },
                onDeleteAtomic = {
                    scope.launch {
                        atomicProtoLab.deleteAtomicFile()
                            .onSuccess {
                                atomicSnapshot = it
                                onShowMessage(it.statusNote)
                            }
                            .onFailure { onShowMessage("AtomicFile delete failed: ${it.message ?: "error"}") }
                    }
                },
                onEncodeProto = {
                    scope.launch {
                        atomicProtoLab.encodeProtoSample(
                            label = atomicPayload,
                            count = 42,
                            timestampMs = System.currentTimeMillis(),
                        )
                            .onSuccess {
                                protoSnapshot = it
                                onShowMessage(it.summary)
                            }
                            .onFailure { onShowMessage("ProtoOutputStream failed: ${it.message ?: "error"}") }
                    }
                },
            )
        }
    }
}

/**
 * Renders the `PRAGMA` diagnostics, WAL toggle, and `SQLiteStatement` batch insert controls.
 */
@Composable
private fun PragmaDiagnosticsSection(
    snapshot: SqlitePragmaSnapshot?,
    onRefresh: () -> Unit,
    onToggleWal: (Boolean) -> Unit,
    onInsertBatch: () -> Unit,
    onClearTables: () -> Unit,
) {
    LabSectionCard(
        title = "Raw SQLite Engine & PRAGMA",
        subtitle = "SQLiteOpenHelper + SQLiteDatabase + SQLiteStatement",
        icon = Icons.Filled.Storage,
        badge = {
            if (snapshot != null) {
                LabStatusBadge(
                    text = snapshot.journalMode.uppercase(),
                    tone = if (snapshot.walEnabled) LabTone.SUCCESS else LabTone.NEUTRAL,
                )
            }
        },
    ) {
        LabSwitchRow(
            title = "Write-Ahead Logging (WAL)",
            subtitle = "Toggle SQLiteDatabase.enableWriteAheadLogging()",
            checked = snapshot?.walEnabled ?: false,
            onCheckedChange = onToggleWal,
            enabled = snapshot != null,
        )

        LabActionRow(
            listOf(
                LabAction("Insert 5 (Statement)", onInsertBatch, Icons.Filled.Add),
                LabAction("Refresh PRAGMA", onRefresh, Icons.Filled.Refresh, style = LabActionStyle.OUTLINED),
                LabAction("Clear Tables", onClearTables, Icons.Filled.DeleteSweep, style = LabActionStyle.DESTRUCTIVE),
            ),
        )

        if (snapshot != null) {
            LabMetricGrid(
                metrics = listOf(
                    LabMetric("Rows", snapshot.rowCount.toString(), tone = LabTone.PRIMARY),
                    LabMetric("Page Size", LabFormatters.formatBytes(snapshot.pageSizeBytes)),
                    LabMetric("Freelist", snapshot.freelistCount.toString()),
                    LabMetric("Version", "v${snapshot.dbVersion}"),
                ),
            )
            LabBooleanList(
                "WAL Enabled" to snapshot.walEnabled,
                "Database Integrity OK" to snapshot.integrityOk,
            )
            LabKeyValueList(
                "Journal Mode" to snapshot.journalMode,
                "FTS Engine" to snapshot.ftsTableEngine,
                "Integrity Check" to snapshot.integrityCheckResult,
                "Last Insert Row ID" to snapshot.lastInsertRowId.toString(),
                "Last Changed Rows (API 35+)" to if (snapshot.lastChangedRowCount >= 0) snapshot.lastChangedRowCount.toString() else "N/A (< API 35)",
                "Total Changed Rows (API 35+)" to if (snapshot.totalChangedRowCount >= 0) snapshot.totalChangedRowCount.toString() else "N/A (< API 35)",
                "Max DB Size" to LabFormatters.formatBytes(snapshot.maximumSizeBytes),
                "DB Path" to snapshot.dbPath,
                "Attached DBs" to snapshot.attachedDbs,
                "Compile Options" to snapshot.compileOptionsSummary,
                monospace = true,
            )
        }
    }
}

/**
 * Renders the `SQLiteQueryBuilder` filter, forward-only `CursorWindow` toggle, and `SQLiteCursor` metadata.
 */
@Composable
private fun QueryBuilderCursorSection(
    tagFilter: String,
    onTagFilterChange: (String) -> Unit,
    forwardOnly: Boolean,
    onForwardOnlyChange: (Boolean) -> Unit,
    inspection: SqliteCursorInspection?,
    onRunQuery: () -> Unit,
) {
    LabSectionCard(
        title = "SQLiteQueryBuilder & SQLiteCursor",
        subtitle = "Strict query builder + CursorWindow inspection",
        icon = Icons.Filled.Code,
    ) {
        LabTextField(
            value = tagFilter,
            onValueChange = onTagFilterChange,
            label = "Tag filter (optional LIKE)",
            placeholder = "e.g. wal_bench",
        )
        LabSwitchRow(
            title = "Forward-Only CursorWindow (API 28+)",
            subtitle = "SQLiteCursor.setFillWindowForwardOnly()",
            checked = forwardOnly,
            onCheckedChange = onForwardOnlyChange,
        )
        LabActionRow(
            listOf(
                LabAction("Run QueryBuilder", onRunQuery, Icons.Filled.Search),
            ),
        )
        if (inspection != null) {
            LabCodeBlock(text = inspection.builtQuerySql, title = "Built SQL", maxHeight = 100.dp)
            LabKeyValueList(
                "Row Count" to inspection.rowCount.toString(),
                "Columns" to inspection.columnNames.joinToString(", "),
                "Forward-Only Window" to inspection.forwardOnlyWindow.toString(),
                "Cursor DB Path" to inspection.databasePath,
                monospace = true,
            )
            if (inspection.sampleRows.isNotEmpty()) {
                LabCodeBlock(
                    text = inspection.sampleRows.joinToString("\n"),
                    title = "Sample Rows",
                    maxHeight = 140.dp,
                )
            }
        }
    }
}

/**
 * Renders the `validateSql()`, `EXPLAIN QUERY PLAN`, and FTS4 `MATCH` query section.
 */
@Composable
private fun ExplainAndFtsSection(
    ftsTerm: String,
    onFtsTermChange: (String) -> Unit,
    result: SqliteExplainResult?,
    onRunExplain: () -> Unit,
) {
    LabSectionCard(
        title = "EXPLAIN QUERY PLAN & FTS4",
        subtitle = "validateSql() + read-only transaction + FTS4 MATCH",
        icon = Icons.Filled.Search,
    ) {
        LabTextField(
            value = ftsTerm,
            onValueChange = onFtsTermChange,
            label = "FTS4 search term (blank for table scan)",
            placeholder = "e.g. wal, seq",
        )
        LabActionRow(
            listOf(
                LabAction("Explain & Search", onRunExplain, Icons.Filled.Search),
            ),
        )
        if (result != null) {
            LabBooleanList("SQLiteDatabase.validateSql" to result.isValidSql)
            LabKeyValueRow(label = "Validation Note", value = result.validationNote)
            LabCodeBlock(text = result.sql, title = "Target SQL", maxHeight = 90.dp)
            LabCodeBlock(
                text = result.explainPlanLines.joinToString("\n").ifEmpty { "(no plan lines)" },
                title = "EXPLAIN QUERY PLAN",
                maxHeight = 120.dp,
            )
            if (result.ftsMatches.isNotEmpty()) {
                LabCodeBlock(
                    text = result.ftsMatches.joinToString("\n"),
                    title = "FTS4 Matches (${result.ftsMatches.size})",
                    maxHeight = 140.dp,
                )
            }
        }
    }
}

/**
 * Renders `ResourcesLoader` (API 30+) attach/detach controls and `OverlayManager` (API 34+) inspection.
 */
@Composable
private fun ResourcesOverlaySection(
    snapshot: ResourcesOverlaySnapshot,
    onInspect: () -> Unit,
    onAttachLoader: () -> Unit,
    onDetachLoader: () -> Unit,
) {
    LabSectionCard(
        title = "ResourcesLoader & OverlayManager",
        subtitle = "android.content.res.loader.* (API 30+) & android.content.om.* (API 34+)",
        icon = Icons.Filled.Layers,
        badge = {
            LabStatusBadge(
                text = if (snapshot.loaderAttached) "Loader Attached" else "Loader Idle",
                tone = if (snapshot.loaderAttached) LabTone.SUCCESS else LabTone.NEUTRAL,
            )
        },
    ) {
        LabBooleanList(
            "OverlayManager (API 34+)" to snapshot.overlayManagerSupported,
            "ResourcesLoader (API 30+)" to snapshot.resourcesLoaderSupported,
            "Diagnostic Loader Attached" to snapshot.loaderAttached,
        )
        LabKeyValueList(
            "Provider Count" to snapshot.providerCount.toString(),
            "AssetsProvider Status" to snapshot.assetsProviderStatus,
            "Last Status" to snapshot.statusMessage,
            "App Overlays" to snapshot.appOverlays.size.toString(),
            "System Overlays" to snapshot.systemOverlays.size.toString(),
        )
        LabActionRow(
            listOf(
                LabAction("Attach Empty Loader", onAttachLoader, Icons.Filled.Add),
                LabAction("Detach Loader", onDetachLoader, Icons.Filled.DeleteSweep, style = LabActionStyle.OUTLINED),
                LabAction("Refresh Overlays", onInspect, Icons.Filled.Refresh, style = LabActionStyle.TONAL),
            ),
        )
        if (snapshot.appOverlays.isNotEmpty() || snapshot.systemOverlays.isNotEmpty()) {
            LabCollapsibleSection(
                title = "OverlayInfo Entries (${snapshot.appOverlays.size + snapshot.systemOverlays.size})",
                initialExpanded = false,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    (snapshot.appOverlays + snapshot.systemOverlays).forEachIndexed { idx, entry ->
                        if (idx > 0) HorizontalDivider()
                        OverlayEntryRow(entry = entry)
                    }
                }
            }
        }
    }
}

/**
 * Renders a single [OverlayEntrySnapshot] item inside the collapsible overlay list.
 */
@Composable
private fun OverlayEntryRow(entry: OverlayEntrySnapshot) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(entry.overlayName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        LabKeyValueList(
            "Target Package" to entry.targetPackageName,
            "Overlayable" to entry.targetOverlayableName,
            "Identifier" to entry.identifierSummary,
            monospace = true,
        )
    }
}

/**
 * Renders controls and results for `SQLiteRawStatement` (API 35+), `createInMemory`,
 * `deleteDatabase`, transaction listeners, and `execPerConnectionSQL` (API 30+).
 */
@Composable
private fun AdvancedSqliteEngineSection(
    rawStatementResult: SqliteRawStatementResult?,
    inMemoryResult: SqliteInMemoryProbeResult?,
    txListenerResult: SqliteTransactionListenerResult?,
    perConnSqlResult: SqlitePerConnectionSqlResult?,
    onRunRawStatement: () -> Unit,
    onRunInMemoryProbe: () -> Unit,
    onRunTxListeners: () -> Unit,
    onRunPerConnSql: () -> Unit,
) {
    LabSectionCard(
        title = "SQLite RawStatement & Pool APIs",
        subtitle = "SQLiteRawStatement (API 35+), createInMemory, TxListeners, execPerConnectionSQL (API 30+)",
        icon = Icons.Filled.Code,
        badge = { LabStatusBadge(text = "API 30–35+", tone = LabTone.INFO) },
    ) {
        LabActionRow(
            listOf(
                LabAction("RawStatement (API 35+)", onRunRawStatement, Icons.Filled.Code),
                LabAction("In-Memory & Delete", onRunInMemoryProbe, Icons.Filled.Storage, style = LabActionStyle.TONAL),
                LabAction("Tx Listeners", onRunTxListeners, Icons.Filled.Refresh, style = LabActionStyle.OUTLINED),
                LabAction("Per-Conn SQL", onRunPerConnSql, Icons.Filled.Layers, style = LabActionStyle.OUTLINED),
            ),
        )

        rawStatementResult?.let { res ->
            LabBooleanList("SQLiteRawStatement (API 35+)" to res.rawStatementSupported)
            LabKeyValueList(
                "Mode" to res.modeLabel,
                "Result Column Count" to res.columnCount.toString(),
                "Status" to res.statusNote,
            )
            if (res.rows.isNotEmpty()) {
                LabCodeBlock(text = res.rows.joinToString("\n"), title = "SQLiteRawStatement Rows")
            }
        }

        inMemoryResult?.let { mem ->
            LabBooleanList(
                "createInMemory(OpenParams) (API 27+)" to mem.inMemorySupported,
                "deleteDatabase(File)" to mem.tempFileDeleted,
            )
            LabKeyValueList(
                "In-Memory Rows" to mem.inMemoryRowCount.toString(),
                "Sample Value" to mem.sampleValue,
                "Status" to mem.statusNote,
            )
        }

        txListenerResult?.let { tx ->
            LabBooleanList("beginTransactionWithListenerReadOnly (API 35+)" to tx.readOnlyListenerSupported)
            LabKeyValueList(
                "NonExclusive Events" to tx.nonExclusiveEvents.joinToString(" → "),
                "ReadOnly Events" to tx.readOnlyEvents.joinToString(" → "),
                "Status" to tx.statusNote,
            )
        }

        perConnSqlResult?.let { perConn ->
            LabBooleanList("execPerConnectionSQL (API 30+)" to perConn.perConnectionSqlSupported)
            LabKeyValueList(
                "Executed SQL" to perConn.executedSql,
                "PRAGMA temp_store" to perConn.tempStoreValue,
                "Status" to perConn.statusNote,
                monospace = true,
            )
        }
    }
}

/**
 * Renders interactive controls and diagnostics for `android.util.AtomicFile` and
 * `android.util.proto.ProtoOutputStream` (API 30+).
 */
@Composable
private fun AtomicFileAndProtoSection(
    payload: String,
    onPayloadChange: (String) -> Unit,
    atomicSnapshot: AtomicFileSnapshot?,
    protoSnapshot: ProtoStreamSnapshot?,
    onWriteAndRead: () -> Unit,
    onSimulateFailWrite: () -> Unit,
    onDeleteAtomic: () -> Unit,
    onEncodeProto: () -> Unit,
) {
    LabSectionCard(
        title = "AtomicFile & ProtoOutputStream",
        subtitle = "Crash-safe AtomicFile + binary ProtoOutputStream (API 30+)",
        icon = Icons.Filled.Storage,
        badge = { LabStatusBadge(text = "Atomic + Proto", tone = LabTone.PRIMARY) },
    ) {
        LabTextField(
            value = payload,
            onValueChange = onPayloadChange,
            label = "Payload / Proto Label",
            placeholder = "droidsample_atomic_v1",
        )
        LabActionRow(
            listOf(
                LabAction("Atomic Write & Read", onWriteAndRead, Icons.Filled.Add),
                LabAction("Simulate failWrite()", onSimulateFailWrite, Icons.Filled.Refresh, style = LabActionStyle.TONAL),
                LabAction("Delete AtomicFile", onDeleteAtomic, Icons.Filled.DeleteSweep, style = LabActionStyle.OUTLINED),
                LabAction("Encode Protobuf", onEncodeProto, Icons.Filled.Code, style = LabActionStyle.TONAL),
            ),
        )

        atomicSnapshot?.let { snap ->
            LabBooleanList(
                "File Exists" to snap.fileExists,
                "openRead() Verified" to snap.openReadVerified,
            )
            LabKeyValueList(
                "File Path" to snap.filePath,
                "Byte Count" to LabFormatters.formatBytes(snap.byteCount.toLong()),
                "Last Modified" to LabFormatters.formatTimestamp(snap.lastModifiedMs, withDate = true),
                "Status" to snap.statusNote,
                monospace = true,
            )
            LabCodeBlock(text = snap.contentPreview, title = "AtomicFile Content")
        }

        protoSnapshot?.let { proto ->
            LabBooleanList("ProtoOutputStream (API 30+)" to proto.protoStreamSupported)
            LabKeyValueList(
                "Encoded Bytes" to proto.byteCount.toString(),
                "Raw Buffer Size" to proto.rawSize.toString(),
                "Summary" to proto.summary,
            )
            if (proto.hexDump.isNotEmpty()) {
                LabCodeBlock(text = proto.hexDump, title = "Protobuf Wire Hex")
            }
        }
    }
}
