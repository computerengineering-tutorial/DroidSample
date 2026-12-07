package com.example.droidsample.appsearch

import android.app.appfunctions.AppFunctionException
import android.app.appfunctions.AppFunctionManager
import android.app.appfunctions.ExecuteAppFunctionRequest
import android.app.appfunctions.ExecuteAppFunctionResponse
import android.app.appsearch.AppSearchBatchResult
import android.app.appsearch.AppSearchManager
import android.app.appsearch.AppSearchResult
import android.app.appsearch.AppSearchSchema
import android.app.appsearch.AppSearchSession
import android.app.appsearch.BatchResultCallback
import android.app.appsearch.GenericDocument
import android.app.appsearch.GetByDocumentIdRequest
import android.app.appsearch.GetSchemaResponse
import android.app.appsearch.GlobalSearchSession
import android.app.appsearch.PutDocumentsRequest
import android.app.appsearch.RemoveByDocumentIdRequest
import android.app.appsearch.ReportUsageRequest
import android.app.appsearch.SearchResult
import android.app.appsearch.SearchSpec
import android.app.appsearch.SearchSuggestionResult
import android.app.appsearch.SearchSuggestionSpec
import android.app.appsearch.SetSchemaRequest
import android.app.appsearch.StorageInfo
import android.content.Context
import android.content.LocusId
import android.os.Build
import android.os.CancellationSignal
import android.os.OutcomeReceiver
import android.view.contentcapture.ContentCaptureManager
import android.view.contentcapture.DataRemovalRequest
import android.view.contentcapture.DataShareRequest
import android.view.contentcapture.DataShareWriteAdapter
import androidx.annotation.RequiresApi
import android.os.ParcelFileDescriptor
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Term matching options mapping to [SearchSpec] term match constants.
 */
enum class TermMatchOption(val label: String, val sdkValue: Int) {
    PREFIX("Prefix", 2),
    EXACT_ONLY("Exact Only", 1)
}

/**
 * Ranking strategy options mapping to [SearchSpec] ranking strategy constants.
 */
enum class RankingStrategyOption(val label: String, val sdkValue: Int) {
    RELEVANCE_SCORE("Relevance", 3),
    DOCUMENT_SCORE("Doc Score", 1),
    CREATION_TIMESTAMP("Newest", 2),
    USAGE_COUNT("Usage Count", 4),
    USAGE_LAST_USED("Last Used", 5),
    NONE("None", 0)
}

/**
 * Sort order options mapping to [SearchSpec] order constants.
 */
enum class SortOrderOption(val label: String, val sdkValue: Int) {
    DESCENDING("Descending", 0),
    ASCENDING("Ascending", 1)
}

/**
 * Result grouping options mapping to [SearchSpec] grouping constants.
 */
enum class GroupingOption(val label: String, val sdkValue: Int) {
    NONE("No Grouping", 0),
    PER_NAMESPACE("Per Namespace", 2),
    PER_PACKAGE("Per Package", 1),
    PER_SCHEMA("Per Schema", 4)
}

/**
 * UI model for a note/snippet document stored in AppSearch.
 */
data class IndexedNoteItem(
    val id: String,
    val namespace: String,
    val title: String,
    val body: String,
    val category: String,
    val score: Int,
    val creationTimestampMillis: Long,
    val rankingSignal: Double = 0.0,
    val snippets: List<String> = emptyList()
)

/**
 * Snapshot of AppSearch storage, namespaces, and schema state.
 *
 * @property sizeBytes Total storage size in bytes.
 * @property aliveDocumentsCount Number of live indexed documents.
 * @property aliveNamespacesCount Number of active namespaces.
 * @property namespaces Sorted list of namespace names.
 * @property schemaTypes Sorted list of registered schema type names.
 * @property schemaVersion Current schema version.
 * @property blobsCount Number of stored blobs (API 36+).
 * @property blobsSizeBytes Total size of stored blobs in bytes (API 36+).
 */
data class AppSearchStorageSnapshot(
    val sizeBytes: Long,
    val aliveDocumentsCount: Int,
    val aliveNamespacesCount: Int,
    val namespaces: List<String>,
    val schemaTypes: List<String>,
    val schemaVersion: Int,
    val blobsCount: Int = 0,
    val blobsSizeBytes: Long = 0L,
)

/**
 * Snapshot of an AppFunction's enabled state and execution output (API 36).
 */
data class AppFunctionStateSnapshot(
    val functionId: String,
    val enabled: Boolean?,
    val stateCode: Int,
    val stateLabel: String,
    val lastExecutionResult: String? = null,
    val errorMessage: String? = null
)

/**
 * Snapshot of [ContentCaptureManager] state and conditions (API 29+).
 */
data class ContentCaptureSnapshot(
    val isSupported: Boolean,
    val isEnabled: Boolean,
    val serviceComponentName: String?,
    val conditionsCount: Int,
    val conditionDescriptions: List<String>,
    val dataShareErrorCodes: Map<String, Int>
)

/**
 * Manager encapsulating Android's on-device [AppSearchManager] (API 31+),
 * [AppFunctionManager] (API 36+), and [ContentCaptureManager] (API 29+).
 */
class AppSearchAiManager(private val context: Context) {

    companion object {
        const val DATABASE_NAME = "droidsample_ai_notes"
        const val SCHEMA_TYPE_NOTE = "Note"
        const val NAMESPACE_NOTES = "notes"
        const val NAMESPACE_SNIPPETS = "snippets"
    }

    private val executor: Executor by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            context.mainExecutor
        } else {
            Executors.newSingleThreadExecutor()
        }
    }

    private var searchSession: AppSearchSession? = null
    private var globalSearchSession: GlobalSearchSession? = null
    private val advancedLab by lazy { AppSearchAdvancedLab(context, executor) }

    fun isAppSearchSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    fun isAppFunctionsSupported(): Boolean = Build.VERSION.SDK_INT >= 36

    fun isContentCaptureSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    fun isSessionActive(): Boolean = searchSession != null

    /**
     * Returns a catalog of [SearchSpec] constant names and values available on this device.
     */
    fun getSearchSpecConstantsCatalog(): List<Pair<String, Int>> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return emptyList()
        return buildList {
            add("TERM_MATCH_EXACT_ONLY" to SearchSpec.TERM_MATCH_EXACT_ONLY)
            add("TERM_MATCH_PREFIX" to SearchSpec.TERM_MATCH_PREFIX)
            add("RANKING_STRATEGY_NONE" to SearchSpec.RANKING_STRATEGY_NONE)
            add("RANKING_STRATEGY_DOCUMENT_SCORE" to SearchSpec.RANKING_STRATEGY_DOCUMENT_SCORE)
            add("RANKING_STRATEGY_CREATION_TIMESTAMP" to SearchSpec.RANKING_STRATEGY_CREATION_TIMESTAMP)
            add("RANKING_STRATEGY_RELEVANCE_SCORE" to SearchSpec.RANKING_STRATEGY_RELEVANCE_SCORE)
            add("RANKING_STRATEGY_USAGE_COUNT" to SearchSpec.RANKING_STRATEGY_USAGE_COUNT)
            add(
                "RANKING_STRATEGY_USAGE_LAST_USED_TIMESTAMP" to
                    SearchSpec.RANKING_STRATEGY_USAGE_LAST_USED_TIMESTAMP
            )
            add("ORDER_ASCENDING" to SearchSpec.ORDER_ASCENDING)
            add("ORDER_DESCENDING" to SearchSpec.ORDER_DESCENDING)
            add("GROUPING_TYPE_PER_PACKAGE" to SearchSpec.GROUPING_TYPE_PER_PACKAGE)
            add("GROUPING_TYPE_PER_NAMESPACE" to SearchSpec.GROUPING_TYPE_PER_NAMESPACE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                add("GROUPING_TYPE_PER_SCHEMA" to SearchSpec.GROUPING_TYPE_PER_SCHEMA)
                add("RANKING_STRATEGY_ADVANCED_RANKING_EXPRESSION" to SearchSpec.RANKING_STRATEGY_ADVANCED_RANKING_EXPRESSION)
                add("RANKING_STRATEGY_JOIN_AGGREGATE_SCORE" to SearchSpec.RANKING_STRATEGY_JOIN_AGGREGATE_SCORE)
                add("RANKING_STRATEGY_SYSTEM_USAGE_COUNT" to SearchSpec.RANKING_STRATEGY_SYSTEM_USAGE_COUNT)
                add(
                    "RANKING_STRATEGY_SYSTEM_USAGE_LAST_USED_TIMESTAMP" to
                        SearchSpec.RANKING_STRATEGY_SYSTEM_USAGE_LAST_USED_TIMESTAMP
                )
            }
            if (Build.VERSION.SDK_INT >= 36) {
                add("EMBEDDING_SEARCH_METRIC_TYPE_DEFAULT" to SearchSpec.EMBEDDING_SEARCH_METRIC_TYPE_DEFAULT)
                add("EMBEDDING_SEARCH_METRIC_TYPE_COSINE" to SearchSpec.EMBEDDING_SEARCH_METRIC_TYPE_COSINE)
                add(
                    "EMBEDDING_SEARCH_METRIC_TYPE_DOT_PRODUCT" to
                        SearchSpec.EMBEDDING_SEARCH_METRIC_TYPE_DOT_PRODUCT
                )
                add(
                    "EMBEDDING_SEARCH_METRIC_TYPE_EUCLIDEAN" to
                        SearchSpec.EMBEDDING_SEARCH_METRIC_TYPE_EUCLIDEAN
                )
            }
        }
    }

    /**
     * Initializes local [AppSearchSession], registers the `Note` [AppSearchSchema],
     * and probes [GlobalSearchSession] availability.
     */
    suspend fun initializeSession(): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Result.failure(UnsupportedOperationException("AppSearch requires Android 12 (API 31)+"))
        }
        return initializeSessionApi31()
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun initializeSessionApi31(): Result<String> {
        val manager = context.getSystemService(AppSearchManager::class.java)
            ?: return Result.failure(IllegalStateException("AppSearchManager unavailable"))

        val sessionResult = suspendCancellableCoroutine<AppSearchResult<AppSearchSession>> { cont ->
            val searchContext = AppSearchManager.SearchContext.Builder(DATABASE_NAME).build()
            manager.createSearchSession(searchContext, executor) { result ->
                if (cont.isActive) cont.resume(result)
            }
        }

        if (!sessionResult.isSuccess || sessionResult.resultValue == null) {
            return Result.failure(
                IllegalStateException(
                    "createSearchSession failed (${sessionResult.resultCode}): ${sessionResult.errorMessage}"
                )
            )
        }

        val session = sessionResult.resultValue!!
        searchSession?.close()
        searchSession = session

        val schema = AppSearchSchema.Builder(SCHEMA_TYPE_NOTE)
            .addProperty(
                AppSearchSchema.StringPropertyConfig.Builder("title")
                    .setCardinality(AppSearchSchema.PropertyConfig.CARDINALITY_REQUIRED)
                    .setTokenizerType(AppSearchSchema.StringPropertyConfig.TOKENIZER_TYPE_PLAIN)
                    .setIndexingType(AppSearchSchema.StringPropertyConfig.INDEXING_TYPE_PREFIXES)
                    .build()
            )
            .addProperty(
                AppSearchSchema.StringPropertyConfig.Builder("body")
                    .setCardinality(AppSearchSchema.PropertyConfig.CARDINALITY_OPTIONAL)
                    .setTokenizerType(AppSearchSchema.StringPropertyConfig.TOKENIZER_TYPE_PLAIN)
                    .setIndexingType(AppSearchSchema.StringPropertyConfig.INDEXING_TYPE_PREFIXES)
                    .build()
            )
            .addProperty(
                AppSearchSchema.StringPropertyConfig.Builder("category")
                    .setCardinality(AppSearchSchema.PropertyConfig.CARDINALITY_OPTIONAL)
                    .setTokenizerType(AppSearchSchema.StringPropertyConfig.TOKENIZER_TYPE_PLAIN)
                    .setIndexingType(AppSearchSchema.StringPropertyConfig.INDEXING_TYPE_EXACT_TERMS)
                    .build()
            )
            .addProperty(
                AppSearchSchema.LongPropertyConfig.Builder("priority")
                    .setCardinality(AppSearchSchema.PropertyConfig.CARDINALITY_OPTIONAL)
                    .setIndexingType(AppSearchSchema.LongPropertyConfig.INDEXING_TYPE_RANGE)
                    .build()
            )
            .build()

        val setSchemaRequest = SetSchemaRequest.Builder()
            .addSchemas(schema)
            .setForceOverride(true)
            .build()

        val setSchemaResult = suspendCancellableCoroutine<AppSearchResult<*>> { cont ->
            session.setSchema(setSchemaRequest, executor, executor) { result ->
                if (cont.isActive) cont.resume(result)
            }
        }

        if (!setSchemaResult.isSuccess) {
            return Result.failure(
                IllegalStateException(
                    "setSchema failed (${setSchemaResult.resultCode}): ${setSchemaResult.errorMessage}"
                )
            )
        }

        // Also initialize GlobalSearchSession to verify system-wide search handle
        val globalResult = suspendCancellableCoroutine<AppSearchResult<GlobalSearchSession>> { cont ->
            manager.createGlobalSearchSession(executor) { result ->
                if (cont.isActive) cont.resume(result)
            }
        }
        val globalStatus = if (globalResult.isSuccess && globalResult.resultValue != null) {
            globalSearchSession?.close()
            globalSearchSession = globalResult.resultValue
            "GlobalSearchSession ready"
        } else {
            "GlobalSearchSession unavailable (${globalResult.resultCode})"
        }

        return Result.success("Session initialized ($DATABASE_NAME) • $globalStatus")
    }

    /**
     * Indexes a curated set of sample [GenericDocument] items across two namespaces.
     */
    suspend fun indexSampleNotes(): Result<Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Result.failure(UnsupportedOperationException("AppSearch requires API 31+"))
        }
        val now = System.currentTimeMillis()
        val samples = listOf(
            IndexedNoteItem(
                id = "note-appsearch-1",
                namespace = NAMESPACE_NOTES,
                title = "On-Device AppSearch Indexing",
                body = "AppSearch provides fast prefix matching, relevance ranking, and usage-based scoring locally.",
                category = "architecture",
                score = 95,
                creationTimestampMillis = now - 60_000L
            ),
            IndexedNoteItem(
                id = "note-appfunctions-2",
                namespace = NAMESPACE_NOTES,
                title = "Android 16 AppFunctions",
                body = "AppFunctionManager lets assistants query enabled state and execute structured app actions.",
                category = "ai",
                score = 90,
                creationTimestampMillis = now - 45_000L
            ),
            IndexedNoteItem(
                id = "note-contentcapture-3",
                namespace = NAMESPACE_NOTES,
                title = "ContentCapture & LocusId",
                body = "ContentCaptureManager streams view hierarchy events and supports DataRemovalRequest cleanup.",
                category = "privacy",
                score = 80,
                creationTimestampMillis = now - 30_000L
            ),
            IndexedNoteItem(
                id = "snippet-ranking-4",
                namespace = NAMESPACE_SNIPPETS,
                title = "SearchSpec Ranking Strategies",
                body = "Switch between relevance score, document score, creation timestamp, and usage count.",
                category = "search",
                score = 85,
                creationTimestampMillis = now - 15_000L
            ),
            IndexedNoteItem(
                id = "snippet-embeddings-5",
                namespace = NAMESPACE_SNIPPETS,
                title = "Semantic Embedding Metrics",
                body = "API 36 SearchSpec exposes cosine, dot product, and Euclidean embedding distance metrics.",
                category = "ai",
                score = 88,
                creationTimestampMillis = now
            )
        )
        return putNotesApi31(samples)
    }

    /**
     * Indexes a single user-authored note into AppSearch.
     */
    suspend fun indexCustomNote(
        id: String,
        namespace: String,
        title: String,
        body: String,
        category: String,
        score: Int
    ): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Result.failure(UnsupportedOperationException("AppSearch requires API 31+"))
        }
        val item = IndexedNoteItem(
            id = id,
            namespace = namespace,
            title = title,
            body = body,
            category = category,
            score = score,
            creationTimestampMillis = System.currentTimeMillis()
        )
        return putNotesApi31(listOf(item)).map { Unit }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun putNotesApi31(items: List<IndexedNoteItem>): Result<Int> {
        val session = searchSession
            ?: return Result.failure(IllegalStateException("Initialize AppSearchSession first"))

        val docs = items.map { item ->
            GenericDocument.Builder<GenericDocument.Builder<*>>(
                item.namespace,
                item.id,
                SCHEMA_TYPE_NOTE
            )
                .setScore(item.score)
                .setCreationTimestampMillis(item.creationTimestampMillis)
                .setPropertyString("title", item.title)
                .setPropertyString("body", item.body)
                .setPropertyString("category", item.category)
                .setPropertyLong("priority", item.score.toLong())
                .build()
        }

        val request = PutDocumentsRequest.Builder()
            .addGenericDocuments(docs)
            .build()

        return suspendCancellableCoroutine { cont ->
            session.put(
                request,
                executor,
                object : BatchResultCallback<String, Void> {
                    override fun onResult(result: AppSearchBatchResult<String, Void>) {
                        if (!cont.isActive) return
                        if (result.isSuccess) {
                            cont.resume(Result.success(result.successes.size))
                        } else {
                            val firstFailure = result.failures.entries.firstOrNull()
                            cont.resume(
                                Result.failure(
                                    IllegalStateException(
                                        "Put failed for ${firstFailure?.key}: ${firstFailure?.value?.errorMessage}"
                                    )
                                )
                            )
                        }
                    }

                    override fun onSystemError(throwable: Throwable?) {
                        if (cont.isActive) cont.resume(Result.failure(throwable ?: IllegalStateException("AppSearch system error")))
                    }
                }
            )
        }
    }

    /**
     * Queries indexed documents using [SearchSpec] with configurable term match, ranking, order, and grouping.
     */
    suspend fun searchNotes(
        query: String,
        termMatch: TermMatchOption,
        rankingStrategy: RankingStrategyOption,
        order: SortOrderOption,
        grouping: GroupingOption
    ): Result<List<IndexedNoteItem>> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Result.failure(UnsupportedOperationException("AppSearch requires API 31+"))
        }
        return searchNotesApi31(query, termMatch, rankingStrategy, order, grouping)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun searchNotesApi31(
        query: String,
        termMatch: TermMatchOption,
        rankingStrategy: RankingStrategyOption,
        order: SortOrderOption,
        grouping: GroupingOption
    ): Result<List<IndexedNoteItem>> {
        val session = searchSession
            ?: return Result.failure(IllegalStateException("Initialize AppSearchSession first"))

        val specBuilder = SearchSpec.Builder()
            .addFilterSchemas(SCHEMA_TYPE_NOTE)
            .setTermMatch(mapTermMatch(termMatch))
            .setRankingStrategy(mapRankingStrategy(rankingStrategy))
            .setOrder(
                if (order == SortOrderOption.ASCENDING) {
                    SearchSpec.ORDER_ASCENDING
                } else {
                    SearchSpec.ORDER_DESCENDING
                }
            )
            .setResultCountPerPage(25)
            .setSnippetCount(3)
            .setSnippetCountPerProperty(2)
            .setMaxSnippetSize(120)

        when (grouping) {
            GroupingOption.PER_NAMESPACE ->
                specBuilder.setResultGrouping(SearchSpec.GROUPING_TYPE_PER_NAMESPACE, 5)
            GroupingOption.PER_PACKAGE ->
                specBuilder.setResultGrouping(SearchSpec.GROUPING_TYPE_PER_PACKAGE, 10)
            GroupingOption.PER_SCHEMA -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    specBuilder.setResultGrouping(SearchSpec.GROUPING_TYPE_PER_SCHEMA, 10)
                }
            }
            GroupingOption.NONE -> Unit
        }

        val searchResults = session.search(query, specBuilder.build())
        return try {
            val pageResult = suspendCancellableCoroutine<AppSearchResult<List<SearchResult>>> { cont ->
                searchResults.getNextPage(executor) { result ->
                    if (cont.isActive) cont.resume(result)
                }
            }
            if (!pageResult.isSuccess) {
                Result.failure(
                    IllegalStateException(
                        "Search failed (${pageResult.resultCode}): ${pageResult.errorMessage}"
                    )
                )
            } else {
                val mapped = pageResult.resultValue.orEmpty().map { sr ->
                    val doc = sr.genericDocument
                    val snippets = sr.matchInfos.map { match ->
                        "${match.propertyPath}: ${match.snippet}"
                    }
                    IndexedNoteItem(
                        id = doc.id,
                        namespace = doc.namespace,
                        title = doc.getPropertyString("title").orEmpty(),
                        body = doc.getPropertyString("body").orEmpty(),
                        category = doc.getPropertyString("category").orEmpty(),
                        score = doc.score,
                        creationTimestampMillis = doc.creationTimestampMillis,
                        rankingSignal = sr.rankingSignal,
                        snippets = snippets
                    )
                }
                Result.success(mapped)
            }
        } finally {
            searchResults.close()
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun mapTermMatch(option: TermMatchOption): Int = when (option) {
        TermMatchOption.PREFIX -> SearchSpec.TERM_MATCH_PREFIX
        TermMatchOption.EXACT_ONLY -> SearchSpec.TERM_MATCH_EXACT_ONLY
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun mapRankingStrategy(option: RankingStrategyOption): Int = when (option) {
        RankingStrategyOption.RELEVANCE_SCORE -> SearchSpec.RANKING_STRATEGY_RELEVANCE_SCORE
        RankingStrategyOption.DOCUMENT_SCORE -> SearchSpec.RANKING_STRATEGY_DOCUMENT_SCORE
        RankingStrategyOption.CREATION_TIMESTAMP -> SearchSpec.RANKING_STRATEGY_CREATION_TIMESTAMP
        RankingStrategyOption.USAGE_COUNT -> SearchSpec.RANKING_STRATEGY_USAGE_COUNT
        RankingStrategyOption.USAGE_LAST_USED -> SearchSpec.RANKING_STRATEGY_USAGE_LAST_USED_TIMESTAMP
        RankingStrategyOption.NONE -> SearchSpec.RANKING_STRATEGY_NONE
    }

    /**
     * Fetches query suggestions via [AppSearchSession.searchSuggestion] (API 33+).
     */
    suspend fun getSearchSuggestions(prefix: String): Result<List<String>> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return Result.success(emptyList())
        }
        val session = searchSession
            ?: return Result.failure(IllegalStateException("Initialize AppSearchSession first"))
        if (prefix.isBlank()) return Result.success(emptyList())

        val spec = SearchSuggestionSpec.Builder(5)
            .addFilterNamespaces(NAMESPACE_NOTES, NAMESPACE_SNIPPETS)
            .build()

        val result = suspendCancellableCoroutine<AppSearchResult<List<SearchSuggestionResult>>> { cont ->
            session.searchSuggestion(prefix, spec, executor) { res ->
                if (cont.isActive) cont.resume(res)
            }
        }
        return if (result.isSuccess) {
            Result.success(result.resultValue.orEmpty().map { it.suggestedResult })
        } else {
            Result.failure(IllegalStateException(result.errorMessage ?: "Suggestion query failed"))
        }
    }

    /**
     * Retrieves a single document by ID via [AppSearchSession.getByDocumentId].
     */
    suspend fun getNoteById(namespace: String, id: String): Result<IndexedNoteItem?> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Result.failure(UnsupportedOperationException("AppSearch requires API 31+"))
        }
        val session = searchSession
            ?: return Result.failure(IllegalStateException("Initialize AppSearchSession first"))

        val request = GetByDocumentIdRequest.Builder(namespace)
            .addIds(id)
            .build()

        return suspendCancellableCoroutine { cont ->
            session.getByDocumentId(
                request,
                executor,
                object : BatchResultCallback<String, GenericDocument> {
                    override fun onResult(result: AppSearchBatchResult<String, GenericDocument>) {
                        if (!cont.isActive) return
                        val doc = result.successes[id]
                        if (doc != null) {
                            cont.resume(
                                Result.success(
                                    IndexedNoteItem(
                                        id = doc.id,
                                        namespace = doc.namespace,
                                        title = doc.getPropertyString("title").orEmpty(),
                                        body = doc.getPropertyString("body").orEmpty(),
                                        category = doc.getPropertyString("category").orEmpty(),
                                        score = doc.score,
                                        creationTimestampMillis = doc.creationTimestampMillis
                                    )
                                )
                            )
                        } else {
                            cont.resume(Result.success(null))
                        }
                    }

                    override fun onSystemError(throwable: Throwable?) {
                        if (cont.isActive) cont.resume(Result.failure(throwable ?: IllegalStateException("AppSearch system error")))
                    }
                }
            )
        }
    }

    /**
     * Reports document usage via [AppSearchSession.reportUsage] to influence usage-based ranking.
     */
    suspend fun reportNoteUsage(namespace: String, id: String): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Result.failure(UnsupportedOperationException("AppSearch requires API 31+"))
        }
        val session = searchSession
            ?: return Result.failure(IllegalStateException("Initialize AppSearchSession first"))

        val request = ReportUsageRequest.Builder(namespace, id)
            .setUsageTimestampMillis(System.currentTimeMillis())
            .build()

        val result = suspendCancellableCoroutine<AppSearchResult<Void>> { cont ->
            session.reportUsage(request, executor) { res ->
                if (cont.isActive) cont.resume(res)
            }
        }
        return if (result.isSuccess) {
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException(result.errorMessage ?: "reportUsage failed"))
        }
    }

    /**
     * Deletes a document by ID via [AppSearchSession.remove].
     */
    suspend fun removeNote(namespace: String, id: String): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Result.failure(UnsupportedOperationException("AppSearch requires API 31+"))
        }
        val session = searchSession
            ?: return Result.failure(IllegalStateException("Initialize AppSearchSession first"))

        val request = RemoveByDocumentIdRequest.Builder(namespace)
            .addIds(id)
            .build()

        return suspendCancellableCoroutine { cont ->
            session.remove(
                request,
                executor,
                object : BatchResultCallback<String, Void> {
                    override fun onResult(result: AppSearchBatchResult<String, Void>) {
                        if (!cont.isActive) return
                        if (result.isSuccess) {
                            cont.resume(Result.success(Unit))
                        } else {
                            cont.resume(
                                Result.failure(
                                    IllegalStateException(
                                        result.failures[id]?.errorMessage ?: "Remove failed"
                                    )
                                )
                            )
                        }
                    }

                    override fun onSystemError(throwable: Throwable?) {
                        if (cont.isActive) cont.resume(Result.failure(throwable ?: IllegalStateException("AppSearch system error")))
                    }
                }
            )
        }
    }

    /**
     * Reads [StorageInfo], active namespaces, and [GetSchemaResponse] from the active session.
     */
    suspend fun getStorageAndSchemaSnapshot(): Result<AppSearchStorageSnapshot> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Result.failure(UnsupportedOperationException("AppSearch requires API 31+"))
        }
        val session = searchSession
            ?: return Result.failure(IllegalStateException("Initialize AppSearchSession first"))

        val storageRes = suspendCancellableCoroutine<AppSearchResult<StorageInfo>> { cont ->
            session.getStorageInfo(executor) { if (cont.isActive) cont.resume(it) }
        }
        val nsRes = suspendCancellableCoroutine<AppSearchResult<Set<String>>> { cont ->
            session.getNamespaces(executor) { if (cont.isActive) cont.resume(it) }
        }
        val schemaRes = suspendCancellableCoroutine<AppSearchResult<GetSchemaResponse>> { cont ->
            session.getSchema(executor) { if (cont.isActive) cont.resume(it) }
        }

        val storage = storageRes.resultValue
        val namespaces = nsRes.resultValue?.sorted().orEmpty()
        val schema = schemaRes.resultValue
        val blobsCount = if (Build.VERSION.SDK_INT >= 36) storage?.blobsCount ?: 0 else 0
        val blobsSize = if (Build.VERSION.SDK_INT >= 36) storage?.blobsSizeBytes ?: 0L else 0L
        return Result.success(
            AppSearchStorageSnapshot(
                sizeBytes = storage?.sizeBytes ?: 0L,
                aliveDocumentsCount = storage?.aliveDocumentsCount ?: 0,
                aliveNamespacesCount = storage?.aliveNamespacesCount ?: 0,
                namespaces = namespaces,
                schemaTypes = schema?.schemas?.map { it.schemaType }?.sorted().orEmpty(),
                schemaVersion = schema?.version ?: 0,
                blobsCount = blobsCount,
                blobsSizeBytes = blobsSize,
            )
        )
    }

    /**
     * Runs an advanced [SearchSpec] query with embeddings, joins, weights, and projections.
     */
    suspend fun runAdvancedSearchProbe(query: String): Result<AdvancedSearchSnapshot> =
        advancedLab.runAdvancedSearchProbe(searchSession, query)

    /**
     * Exercises [GenericDocument] typed getters/setters, TTL, and qualified ID generation.
     */
    fun inspectGenericDocumentTypedProperties(): Result<String> =
        advancedLab.inspectGenericDocumentTypedProperties()

    /**
     * Runs schema migration ([Migrator]) and [SchemaVisibilityConfig] / [SetSchemaRequest] inspection.
     */
    suspend fun runSchemaMigrationAndVisibilityLab(): Result<SchemaLabSnapshot> =
        advancedLab.runSchemaMigrationAndVisibilityLab(searchSession)

    /**
     * Registers an [android.app.appsearch.observer.ObserverCallback] on [GlobalSearchSession] (API 33+).
     */
    fun registerDocumentObserver(onEvent: (String) -> Unit): Result<String> =
        advancedLab.registerDocumentObserver(globalSearchSession, onEvent)

    /**
     * Unregisters the active [android.app.appsearch.observer.ObserverCallback] (API 33+).
     */
    fun unregisterDocumentObserver(): Result<String> =
        advancedLab.unregisterDocumentObserver(globalSearchSession)

    /**
     * Runs an API 36 [android.app.appsearch.AppSearchBlobHandle] write/commit/read/remove cycle.
     */
    suspend fun runBlobLifecycleLab(payloadText: String): Result<BlobLabSnapshot> =
        advancedLab.runBlobLifecycleLab(searchSession, payloadText)

    /**
     * Probes [AppSearchManager.createEnterpriseGlobalSearchSession] (API 35+).
     */
    suspend fun probeEnterpriseGlobalSearchSession(): Result<String> =
        advancedLab.probeEnterpriseGlobalSearchSession()

    /**
     * Inspects [android.app.appsearch.exceptions.AppSearchException] and [SearchSuggestionSpec] (API 33+).
     */
    fun inspectExceptionsAndSuggestionSpec(prefix: String): String =
        advancedLab.inspectExceptionsAndSuggestionSpec(prefix)

    /**
     * Exercises [android.app.appsearch.SearchSpec.Builder] `clear*` reset methods and
     * [android.app.appsearch.PropertyPath] inspection (API 33+).
     */
    fun inspectSearchSpecClearAndPropertyPath(rawPath: String): String =
        advancedLab.inspectSearchSpecClearAndPropertyPath(rawPath)

    /**
     * Exercises [android.app.appsearch.SetSchemaResponse.Builder] and
     * [android.app.appsearch.GetSchemaResponse.Builder] construction and `clear*` resets.
     */
    fun inspectSchemaResponseBuilders(): String =
        advancedLab.inspectSchemaResponseBuilders()

    /**
     * Closes active [AppSearchSession] and [GlobalSearchSession] instances.
     */
    fun closeSession() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            searchSession?.close()
            globalSearchSession?.close()
        }
        searchSession = null
        globalSearchSession = null
    }

    // -------------------------------------------------------------------------
    // AppFunctionManager (API 36)
    // -------------------------------------------------------------------------

    /**
     * Queries whether [functionId] is enabled via [AppFunctionManager.isAppFunctionEnabled].
     */
    suspend fun queryAppFunctionState(functionId: String): Result<AppFunctionStateSnapshot> {
        if (Build.VERSION.SDK_INT < 36) {
            return Result.failure(UnsupportedOperationException("AppFunctionManager requires Android 16 (API 36)"))
        }
        return queryAppFunctionStateApi36(functionId)
    }

    @RequiresApi(36)
    private suspend fun queryAppFunctionStateApi36(functionId: String): Result<AppFunctionStateSnapshot> {
        val manager = context.getSystemService(AppFunctionManager::class.java)
            ?: return Result.failure(IllegalStateException("AppFunctionManager unavailable"))

        return suspendCancellableCoroutine { cont ->
            manager.isAppFunctionEnabled(
                functionId,
                executor,
                object : OutcomeReceiver<Boolean, Exception> {
                    override fun onResult(enabled: Boolean) {
                        if (!cont.isActive) return
                        val stateCode = if (enabled) {
                            AppFunctionManager.APP_FUNCTION_STATE_ENABLED
                        } else {
                            AppFunctionManager.APP_FUNCTION_STATE_DISABLED
                        }
                        cont.resume(
                            Result.success(
                                AppFunctionStateSnapshot(
                                    functionId = functionId,
                                    enabled = enabled,
                                    stateCode = stateCode,
                                    stateLabel = appFunctionStateLabel(stateCode)
                                )
                            )
                        )
                    }

                    override fun onError(error: Exception) {
                        if (!cont.isActive) return
                        cont.resume(
                            Result.success(
                                AppFunctionStateSnapshot(
                                    functionId = functionId,
                                    enabled = null,
                                    stateCode = AppFunctionManager.APP_FUNCTION_STATE_DEFAULT,
                                    stateLabel = "UNREGISTERED / ERROR",
                                    errorMessage = error.message ?: error.javaClass.simpleName
                                )
                            )
                        )
                    }
                }
            )
        }
    }

    /**
     * Updates an app function's enabled state via [AppFunctionManager.setAppFunctionEnabled].
     */
    suspend fun setAppFunctionState(
        functionId: String,
        newState: Int
    ): Result<AppFunctionStateSnapshot> {
        if (Build.VERSION.SDK_INT < 36) {
            return Result.failure(UnsupportedOperationException("AppFunctionManager requires Android 16 (API 36)"))
        }
        return setAppFunctionStateApi36(functionId, newState)
    }

    @RequiresApi(36)
    private suspend fun setAppFunctionStateApi36(
        functionId: String,
        newState: Int
    ): Result<AppFunctionStateSnapshot> {
        val manager = context.getSystemService(AppFunctionManager::class.java)
            ?: return Result.failure(IllegalStateException("AppFunctionManager unavailable"))

        return suspendCancellableCoroutine { cont ->
            manager.setAppFunctionEnabled(
                functionId,
                newState,
                executor,
                object : OutcomeReceiver<Void, Exception> {
                    override fun onResult(result: Void?) {
                        if (!cont.isActive) return
                        val enabled = when (newState) {
                            AppFunctionManager.APP_FUNCTION_STATE_ENABLED -> true
                            AppFunctionManager.APP_FUNCTION_STATE_DISABLED -> false
                            else -> null
                        }
                        cont.resume(
                            Result.success(
                                AppFunctionStateSnapshot(
                                    functionId = functionId,
                                    enabled = enabled,
                                    stateCode = newState,
                                    stateLabel = appFunctionStateLabel(newState)
                                )
                            )
                        )
                    }

                    override fun onError(error: Exception) {
                        if (!cont.isActive) return
                        cont.resume(
                            Result.failure(
                                IllegalStateException(
                                    "setAppFunctionEnabled failed: ${error.message ?: error.javaClass.simpleName}"
                                )
                            )
                        )
                    }
                }
            )
        }
    }

    /**
     * Executes an app function via [AppFunctionManager.executeAppFunction].
     */
    suspend fun executeSampleAppFunction(
        targetPackage: String,
        functionId: String,
        paramQuery: String
    ): Result<String> {
        if (Build.VERSION.SDK_INT < 36) {
            return Result.failure(UnsupportedOperationException("AppFunctionManager requires Android 16 (API 36)"))
        }
        return executeSampleAppFunctionApi36(targetPackage, functionId, paramQuery)
    }

    @RequiresApi(36)
    private suspend fun executeSampleAppFunctionApi36(
        targetPackage: String,
        functionId: String,
        paramQuery: String
    ): Result<String> {
        val manager = context.getSystemService(AppFunctionManager::class.java)
            ?: return Result.failure(IllegalStateException("AppFunctionManager unavailable"))

        val paramsDoc = GenericDocument.Builder<GenericDocument.Builder<*>>(
            "app_function_params",
            "params-1",
            "AppFunctionParams"
        )
            .setPropertyString("query", paramQuery)
            .build()

        val request = ExecuteAppFunctionRequest.Builder(targetPackage, functionId)
            .setParameters(paramsDoc)
            .build()

        val cancellationSignal = CancellationSignal()
        return suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { cancellationSignal.cancel() }
            manager.executeAppFunction(
                request,
                executor,
                cancellationSignal,
                object : OutcomeReceiver<ExecuteAppFunctionResponse, AppFunctionException> {
                    override fun onResult(response: ExecuteAppFunctionResponse) {
                        if (!cont.isActive) return
                        val doc = response.resultDocument
                        val retVal = doc.getProperty(ExecuteAppFunctionResponse.PROPERTY_RETURN_VALUE)
                        cont.resume(
                            Result.success(
                                "Success: req=${request.functionIdentifier} -> ${request.targetPackageName} " +
                                    "(params=${request.parameters.propertyNames}, reqExtras=${request.extras.size()}) | " +
                                    "resp: id=${doc.id}, schema=${doc.schemaType}, returnVal=$retVal, " +
                                    "respExtras=${response.extras.size()}"
                            )
                        )
                    }

                    override fun onError(error: AppFunctionException) {
                        if (!cont.isActive) return
                        val cat = classifyAppFunctionErrorCategory(error.errorCategory)
                        cont.resume(
                            Result.failure(
                                IllegalStateException(
                                    "AppFunctionException(code=${error.errorCode}, category=$cat, " +
                                        "extras=${error.extras.size()}): ${error.errorMessage}"
                                )
                            )
                        )
                    }
                }
            )
        }
    }

    @RequiresApi(36)
    private fun appFunctionStateLabel(state: Int): String = when (state) {
        AppFunctionManager.APP_FUNCTION_STATE_ENABLED -> "APP_FUNCTION_STATE_ENABLED (1)"
        AppFunctionManager.APP_FUNCTION_STATE_DISABLED -> "APP_FUNCTION_STATE_DISABLED (2)"
        else -> "APP_FUNCTION_STATE_DEFAULT (0)"
    }

    @RequiresApi(36)
    private fun classifyAppFunctionErrorCategory(category: Int): String = when (category) {
        AppFunctionException.ERROR_CATEGORY_REQUEST_ERROR -> "REQUEST_ERROR"
        AppFunctionException.ERROR_CATEGORY_APP -> "APP"
        AppFunctionException.ERROR_CATEGORY_SYSTEM -> "SYSTEM"
        else -> "UNKNOWN"
    }

    /**
     * Returns a catalog of [AppFunctionException] error and category constants (API 36).
     */
    fun getAppFunctionExceptionCatalog(): List<Pair<String, Int>> {
        if (Build.VERSION.SDK_INT < 36) return emptyList()
        return listOf(
            "ERROR_CATEGORY_UNKNOWN" to AppFunctionException.ERROR_CATEGORY_UNKNOWN,
            "ERROR_CATEGORY_REQUEST_ERROR" to AppFunctionException.ERROR_CATEGORY_REQUEST_ERROR,
            "ERROR_CATEGORY_APP" to AppFunctionException.ERROR_CATEGORY_APP,
            "ERROR_CATEGORY_SYSTEM" to AppFunctionException.ERROR_CATEGORY_SYSTEM,
            "ERROR_APP_UNKNOWN_ERROR" to AppFunctionException.ERROR_APP_UNKNOWN_ERROR,
            "ERROR_CANCELLED" to AppFunctionException.ERROR_CANCELLED,
            "ERROR_DENIED" to AppFunctionException.ERROR_DENIED,
            "ERROR_DISABLED" to AppFunctionException.ERROR_DISABLED,
            "ERROR_ENTERPRISE_POLICY_DISALLOWED" to AppFunctionException.ERROR_ENTERPRISE_POLICY_DISALLOWED,
            "ERROR_FUNCTION_NOT_FOUND" to AppFunctionException.ERROR_FUNCTION_NOT_FOUND,
            "ERROR_INVALID_ARGUMENT" to AppFunctionException.ERROR_INVALID_ARGUMENT,
            "ERROR_SYSTEM_ERROR" to AppFunctionException.ERROR_SYSTEM_ERROR,
        )
    }

    // -------------------------------------------------------------------------
    // ContentCaptureManager (API 29+)
    // -------------------------------------------------------------------------

    /**
     * Inspects [ContentCaptureManager] state, service component, conditions, and error constants.
     */
    fun inspectContentCapture(): ContentCaptureSnapshot {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return ContentCaptureSnapshot(
                isSupported = false,
                isEnabled = false,
                serviceComponentName = null,
                conditionsCount = 0,
                conditionDescriptions = emptyList(),
                dataShareErrorCodes = emptyMap()
            )
        }
        return inspectContentCaptureApi29()
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun inspectContentCaptureApi29(): ContentCaptureSnapshot {
        val manager = context.getSystemService(ContentCaptureManager::class.java)
        val conditions = manager?.contentCaptureConditions.orEmpty()
        val errorCodes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            mapOf(
                "DATA_SHARE_ERROR_UNKNOWN" to ContentCaptureManager.DATA_SHARE_ERROR_UNKNOWN,
                "DATA_SHARE_ERROR_CONCURRENT_REQUEST" to
                    ContentCaptureManager.DATA_SHARE_ERROR_CONCURRENT_REQUEST,
                "DATA_SHARE_ERROR_TIMEOUT_INTERRUPTED" to
                    ContentCaptureManager.DATA_SHARE_ERROR_TIMEOUT_INTERRUPTED
            )
        } else {
            emptyMap()
        }
        return ContentCaptureSnapshot(
            isSupported = manager != null,
            isEnabled = manager?.isContentCaptureEnabled == true,
            serviceComponentName = manager?.serviceComponentName?.flattenToShortString(),
            conditionsCount = conditions.size,
            conditionDescriptions = conditions.map { cond ->
                "Locus(${cond.locusId.id}) flags=${cond.flags}"
            },
            dataShareErrorCodes = errorCodes
        )
    }

    /**
     * Toggles [ContentCaptureManager.setContentCaptureEnabled].
     */
    fun setContentCaptureEnabled(enabled: Boolean): Result<Boolean> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return Result.failure(UnsupportedOperationException("ContentCapture requires API 29+"))
        }
        val manager = context.getSystemService(ContentCaptureManager::class.java)
            ?: return Result.failure(IllegalStateException("ContentCaptureManager unavailable"))
        return runCatching {
            manager.isContentCaptureEnabled = enabled
            manager.isContentCaptureEnabled
        }
    }

    /**
     * Dispatches a [DataRemovalRequest] via [ContentCaptureManager.removeData] and inspects its fields.
     */
    fun removeContentCaptureData(
        everything: Boolean,
        locusIdValue: String? = null,
        usePrefixFlag: Boolean = false,
    ): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return Result.failure(UnsupportedOperationException("ContentCapture requires API 29+"))
        }
        val manager = context.getSystemService(ContentCaptureManager::class.java)
            ?: return Result.failure(IllegalStateException("ContentCaptureManager unavailable"))
        return runCatching {
            val builder = DataRemovalRequest.Builder()
            if (everything || locusIdValue.isNullOrBlank()) {
                builder.forEverything()
            } else {
                val flags = if (usePrefixFlag) DataRemovalRequest.FLAG_IS_PREFIX else 0
                builder.addLocusId(LocusId(locusIdValue), flags)
            }
            val request = builder.build()
            manager.removeData(request)
            "DataRemovalRequest(pkg=${request.packageName}, forEverything=${request.isForEverything}, " +
                "locusRequests=${request.locusIdRequests.size}, prefix=$usePrefixFlag) dispatched"
        }
    }

    /**
     * Shares structured data with the ContentCapture service via [ContentCaptureManager.shareData] (API 30+).
     */
    suspend fun shareContentCaptureData(
        locusIdValue: String,
        mimeType: String,
        payload: String,
    ): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(UnsupportedOperationException("ContentCaptureManager.shareData requires API 30+"))
        }
        val manager = context.getSystemService(ContentCaptureManager::class.java)
            ?: return Result.failure(IllegalStateException("ContentCaptureManager unavailable"))
        val request = DataShareRequest(LocusId(locusIdValue.ifBlank { "locus-notes-1" }), mimeType)
        return suspendCancellableCoroutine { cont ->
            try {
                manager.shareData(
                    request,
                    executor,
                    object : DataShareWriteAdapter {
                        override fun onWrite(destination: ParcelFileDescriptor) {
                            runCatching {
                                ParcelFileDescriptor.AutoCloseOutputStream(destination).use { out ->
                                    out.write(payload.toByteArray(Charsets.UTF_8))
                                    out.flush()
                                }
                            }
                            if (cont.isActive) {
                                cont.resume(
                                    Result.success(
                                        "shareData wrote ${payload.length} chars (locus=${request.locusId?.id ?: "none"}, mime=${request.mimeType})"
                                    )
                                )
                            }
                        }

                        override fun onRejected() {
                            if (cont.isActive) {
                                cont.resume(Result.success("DataShareRequest rejected by ContentCapture service"))
                            }
                        }

                        override fun onError(errorCode: Int) {
                            if (cont.isActive) {
                                cont.resume(Result.success("DataShareRequest errorCode=$errorCode"))
                            }
                        }
                    }
                )
            } catch (e: Exception) {
                if (cont.isActive) cont.resume(Result.failure(e))
            }
        }
    }
}
