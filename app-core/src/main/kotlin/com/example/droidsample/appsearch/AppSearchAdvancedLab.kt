package com.example.droidsample.appsearch

import android.app.appsearch.AppSearchBlobHandle
import android.app.appsearch.AppSearchManager
import android.app.appsearch.AppSearchResult
import android.app.appsearch.AppSearchSchema
import android.app.appsearch.AppSearchSession
import android.app.appsearch.CommitBlobResponse
import android.app.appsearch.EnterpriseGlobalSearchSession
import android.app.appsearch.GenericDocument
import android.app.appsearch.GetSchemaResponse
import android.app.appsearch.GlobalSearchSession
import android.app.appsearch.JoinSpec
import android.app.appsearch.Migrator
import android.app.appsearch.OpenBlobForReadResponse
import android.app.appsearch.OpenBlobForWriteResponse
import android.app.appsearch.PackageIdentifier
import android.app.appsearch.PropertyPath
import android.app.appsearch.RemoveBlobResponse
import android.app.appsearch.SchemaVisibilityConfig
import android.app.appsearch.SearchResult
import android.app.appsearch.SearchSpec
import android.app.appsearch.SearchSuggestionSpec
import android.app.appsearch.SetBlobVisibilityRequest
import android.app.appsearch.SetSchemaRequest
import android.app.appsearch.SetSchemaResponse
import android.app.appsearch.EmbeddingVector
import android.app.appsearch.exceptions.AppSearchException
import android.app.appsearch.observer.DocumentChangeInfo
import android.app.appsearch.observer.ObserverCallback
import android.app.appsearch.observer.ObserverSpec
import android.app.appsearch.observer.SchemaChangeInfo
import android.app.appsearch.util.DocumentIdUtil
import android.content.Context
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.annotation.RequiresApi
import java.security.MessageDigest
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Snapshot of an advanced [SearchSpec] query exercising embeddings, joins, weights, and projections.
 *
 * @property query Query string executed.
 * @property resultCount Number of matched [SearchResult] entries.
 * @property advancedRankingExpr Configured advanced ranking expression.
 * @property embeddingMetricType Configured default embedding search metric type.
 * @property joinChildExpr Configured [JoinSpec] child property expression.
 * @property searchSourceLogTag Configured search source log tag.
 * @property specSummary Multi-line summary of inspected [SearchSpec] and [SearchResult] properties.
 */
data class AdvancedSearchSnapshot(
    val query: String,
    val resultCount: Int,
    val advancedRankingExpr: String,
    val embeddingMetricType: Int,
    val joinChildExpr: String,
    val searchSourceLogTag: String,
    val specSummary: String,
)

/**
 * Snapshot of schema migration, parent types, and visibility configuration in AppSearch.
 *
 * @property schemaVersion Schema version reported by [GetSchemaResponse].
 * @property schemaTypes Registered schema type names.
 * @property migratorsCount Number of [Migrator] entries configured on [SetSchemaRequest].
 * @property hiddenFromSystemCount Number of schemas hidden from system surfaces.
 * @property visibilitySummary Multi-line summary of visibility configs, permissions, and migrators.
 */
data class SchemaLabSnapshot(
    val schemaVersion: Int,
    val schemaTypes: List<String>,
    val migratorsCount: Int,
    val hiddenFromSystemCount: Int,
    val visibilitySummary: String,
)

/**
 * Snapshot of an API 36 [AppSearchBlobHandle] write, commit, visibility, and read-back cycle.
 *
 * @property sha256Hex Hex-encoded SHA-256 digest of the blob payload.
 * @property namespace Namespace associated with the blob handle.
 * @property writtenBytes Number of bytes written to the blob descriptor.
 * @property readBackText UTF-8 text read back after committing the blob.
 * @property status Human-readable status of the blob lifecycle.
 */
data class BlobLabSnapshot(
    val sha256Hex: String,
    val namespace: String,
    val writtenBytes: Int,
    val readBackText: String,
    val status: String,
)

/**
 * Advanced AppSearch laboratory covering API 31–36 SDK surfaces:
 * - [SearchSpec], [EmbeddingVector], [JoinSpec], [SearchResult] inspection
 * - [GenericDocument] typed getters/setters, TTL, and [DocumentIdUtil.createQualifiedId]
 * - [Migrator], [SchemaVisibilityConfig], [SetSchemaRequest], and [GetSchemaResponse]
 * - [ObserverCallback], [ObserverSpec], [DocumentChangeInfo], [SchemaChangeInfo]
 * - [AppSearchBlobHandle] write/commit/read/visibility/remove (API 36)
 * - [EnterpriseGlobalSearchSession] probe (API 35+)
 * - [AppSearchException] and [AppSearchResult] diagnostics
 */
class AppSearchAdvancedLab(
    private val context: Context,
    private val executor: Executor,
) {
    private var activeObserver: ObserverCallback? = null

    /**
     * Runs an advanced [SearchSpec] query exercising property weights, projections, filters,
     * [JoinSpec] (API 34+), [EmbeddingVector] (API 36+), and [SearchSpec] / [SearchResult] getters.
     */
    suspend fun runAdvancedSearchProbe(
        session: AppSearchSession?,
        query: String,
    ): Result<AdvancedSearchSnapshot> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Result.failure(UnsupportedOperationException("AppSearch requires API 31+"))
        }
        val activeSession = session
            ?: return Result.failure(IllegalStateException("Initialize AppSearchSession first"))
        return runAdvancedSearchProbeApi31(activeSession, query)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun runAdvancedSearchProbeApi31(
        session: AppSearchSession,
        query: String,
    ): Result<AdvancedSearchSnapshot> {
        // Exercise clear* builder methods on a scratch builder first
        val scratchBuilder = SearchSpec.Builder()
            .addFilterDocumentIds("note-appsearch-1")
            .addFilterPackageNames(context.packageName)
            .addProjection(SearchSpec.PROJECTION_SCHEMA_TYPE_WILDCARD, listOf("title"))
            .setPropertyWeights(AppSearchAiManager.SCHEMA_TYPE_NOTE, mapOf("title" to 2.0))
            .setResultGrouping(SearchSpec.GROUPING_TYPE_PER_NAMESPACE, 2)
            .clearProjections()
            .clearPropertyWeights()
            .clearResultGrouping()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nested = SearchSpec.Builder().build()
            scratchBuilder
                .setJoinSpec(JoinSpec.Builder("relatedNoteId").setNestedSearch("", nested).build())
                .clearJoinSpec()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            scratchBuilder
                .addSearchStringParameters("ai")
                .setSearchSourceLogTag("scratch")
                .clearSearchStringParameters()
                .clearSearchSourceLogTag()
        }
        scratchBuilder.build()

        // Build full advanced SearchSpec
        val specBuilder = SearchSpec.Builder()
            .addFilterSchemas(AppSearchAiManager.SCHEMA_TYPE_NOTE, SearchSpec.SCHEMA_TYPE_WILDCARD)
            .addFilterPackageNames(context.packageName)
            .addProjection(AppSearchAiManager.SCHEMA_TYPE_NOTE, listOf("title", "body", "category"))
            .setTermMatch(SearchSpec.TERM_MATCH_PREFIX)
            .setResultCountPerPage(10)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            specBuilder
                .addProjectionPaths(
                    SearchSpec.PROJECTION_SCHEMA_TYPE_WILDCARD,
                    listOf(PropertyPath("title")),
                )
                .setPropertyWeights(AppSearchAiManager.SCHEMA_TYPE_NOTE, mapOf("title" to 2.5, "body" to 1.0))
                .setPropertyWeightPaths(
                    AppSearchAiManager.SCHEMA_TYPE_NOTE,
                    mapOf(PropertyPath("category") to 1.5),
                )
                .setNumericSearchEnabled(true)
                .setVerbatimSearchEnabled(true)
                .setListFilterQueryLanguageEnabled(true)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nestedSpec = SearchSpec.Builder()
                .addFilterSchemas(AppSearchAiManager.SCHEMA_TYPE_NOTE)
                .build()
            val joinSpec = JoinSpec.Builder("relatedNoteId")
                .setChildPropertyExpression("this.qualifiedId()")
                .setAggregationScoringStrategy(JoinSpec.AGGREGATION_SCORING_MAX_RANKING_SIGNAL)
                .setMaxJoinedResultCount(3)
                .setNestedSearch("", nestedSpec)
                .build()
            specBuilder
                .addFilterProperties(AppSearchAiManager.SCHEMA_TYPE_NOTE, listOf("title", "body"))
                .addFilterPropertyPaths(
                    AppSearchAiManager.SCHEMA_TYPE_NOTE,
                    listOf(PropertyPath("category")),
                )
                .setJoinSpec(joinSpec)
                .setRankingStrategy("this.documentScore() + this.relevanceScore()")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            specBuilder
                .addInformationalRankingExpressions("this.documentScore()")
                .addSearchStringParameters("AppSearch", "Android")
                .setSearchSourceLogTag("droidsample_advanced_lab")
        }

        if (Build.VERSION.SDK_INT >= 36) {
            val queryVector = EmbeddingVector(floatArrayOf(0.85f, 0.35f, 0.15f), "droid-embed-v1")
            specBuilder
                .addEmbeddingParameters(queryVector)
                .setDefaultEmbeddingSearchMetricType(SearchSpec.EMBEDDING_SEARCH_METRIC_TYPE_COSINE)
                .setListFilterHasPropertyFunctionEnabled(true)
                .setListFilterMatchScoreExpressionFunctionEnabled(true)
                .setScorablePropertyRankingEnabled(true)
        }

        val spec = specBuilder.build()
        val copySpec = SearchSpec.Builder(spec).build()

        val searchResults = session.search(query, copySpec)
        val pageResult = try {
            suspendCancellableCoroutine<AppSearchResult<List<SearchResult>>> { cont ->
                searchResults.getNextPage(executor) { res ->
                    if (cont.isActive) cont.resume(res)
                }
            }
        } finally {
            searchResults.close()
        }

        if (!pageResult.isSuccess) {
            return Result.failure(
                AppSearchException(
                    pageResult.resultCode,
                    pageResult.errorMessage ?: "Advanced search failed",
                ),
            )
        }

        val results = pageResult.resultValue.orEmpty()
        val firstResult = results.firstOrNull()
        val lines = buildList {
            add("matched=${results.size}, termMatch=${copySpec.termMatch}, order=${copySpec.order}")
            add("filterPackages=${copySpec.filterPackageNames}, filterSchemas=${copySpec.filterSchemas}")
            add("filterDocIds=${copySpec.filterDocumentIds}, projections=${copySpec.projections.keys}")
            add("maxSnippet=${copySpec.maxSnippetSize}, snippetCount=${copySpec.snippetCount}, perProp=${copySpec.snippetCountPerProperty}")
            add("groupingFlags=${copySpec.resultGroupingTypeFlags}, groupingLimit=${copySpec.resultGroupingLimit}")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add("numeric=${copySpec.isNumericSearchEnabled}, verbatim=${copySpec.isVerbatimSearchEnabled}, listFilterQL=${copySpec.isListFilterQueryLanguageEnabled}")
                add("projectionPaths=${copySpec.projectionPaths.keys}, weights=${copySpec.propertyWeights}, weightPaths=${copySpec.propertyWeightPaths}")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                add("filterProps=${copySpec.filterProperties}, advRanking='${copySpec.advancedRankingExpression}'")
                add("joinChild=${copySpec.joinSpec?.childPropertyExpression}, joinMax=${copySpec.joinSpec?.maxJoinedResultCount}, joinAgg=${copySpec.joinSpec?.aggregationScoringStrategy}")
                add("joinNestedQuery='${copySpec.joinSpec?.nestedQuery}', joinNestedSpec=${copySpec.joinSpec?.nestedSearchSpec != null}")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                add("infoRankingExprs=${copySpec.informationalRankingExpressions}")
                add("searchParams=${copySpec.searchStringParameters}, logTag=${copySpec.searchSourceLogTag}")
            }
            if (Build.VERSION.SDK_INT >= 36) {
                add("embeddingMetric=${copySpec.defaultEmbeddingSearchMetricType}, embeddings=${copySpec.embeddingParameters.size}")
                add("hasPropFn=${copySpec.isListFilterHasPropertyFunctionEnabled}, matchScoreFn=${copySpec.isListFilterMatchScoreExpressionFunctionEnabled}, scorable=${copySpec.isScorablePropertyRankingEnabled}")
            }
            if (firstResult != null) {
                add("firstResult: db=${firstResult.databaseName}, pkg=${firstResult.packageName}")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    add("joinedCount=${firstResult.joinedResults.size}, parentTypes=${firstResult.parentTypeMap}")
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    add("infoSignals=${firstResult.informationalRankingSignals}")
                }
            }
        }

        return Result.success(
            AdvancedSearchSnapshot(
                query = query,
                resultCount = results.size,
                advancedRankingExpr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    copySpec.advancedRankingExpression
                } else {
                    "N/A (API 34+)"
                },
                embeddingMetricType = if (Build.VERSION.SDK_INT >= 36) {
                    copySpec.defaultEmbeddingSearchMetricType
                } else {
                    0
                },
                joinChildExpr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    copySpec.joinSpec?.childPropertyExpression ?: "none"
                } else {
                    "N/A (API 34+)"
                },
                searchSourceLogTag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    copySpec.searchSourceLogTag ?: "none"
                } else {
                    "N/A (API 35+)"
                },
                specSummary = lines.joinToString("\n"),
            ),
        )
    }

    /**
     * Exercises [GenericDocument] & [GenericDocument.Builder] typed setters/getters, TTL,
     * `clearProperty`, [DocumentIdUtil.createQualifiedId] (API 33+), and [EmbeddingVector] (API 36+).
     */
    fun inspectGenericDocumentTypedProperties(): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Result.failure(UnsupportedOperationException("AppSearch requires API 31+"))
        }
        return inspectGenericDocumentTypedPropertiesApi31()
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun inspectGenericDocumentTypedPropertiesApi31(): Result<String> {
        val nestedDoc = GenericDocument.Builder<GenericDocument.Builder<*>>(
            AppSearchAiManager.NAMESPACE_SNIPPETS,
            "nested-1",
            AppSearchAiManager.SCHEMA_TYPE_NOTE,
        )
            .setPropertyString("title", "Nested Child")
            .build()

        val builder = GenericDocument.Builder<GenericDocument.Builder<*>>(
            AppSearchAiManager.NAMESPACE_NOTES,
            "typed-probe-1",
            AppSearchAiManager.SCHEMA_TYPE_NOTE,
        )
            .setTtlMillis(3_600_000L)
            .setPropertyBoolean("pinned", true, false)
            .setPropertyDouble("weight", 1.75, 2.25)
            .setPropertyBytes("rawDigest", byteArrayOf(0x0A, 0x0B, 0x0C))
            .setPropertyLong("priority", 42L, 99L)
            .setPropertyString("title", "Typed Probe", "Secondary")
            .setPropertyDocument("child", nestedDoc)
            .setPropertyString("tempTag", "to-be-cleared")
            .clearProperty("tempTag")

        if (Build.VERSION.SDK_INT >= 36) {
            val vec = EmbeddingVector(floatArrayOf(0.1f, 0.5f, 0.9f), "probe-v1")
            val blobHandle = AppSearchBlobHandle.createWithSha256(
                sha256("typed-blob"),
                context.packageName,
                AppSearchAiManager.DATABASE_NAME,
                AppSearchAiManager.NAMESPACE_NOTES,
            )
            builder
                .setPropertyEmbedding("embedding", vec)
                .setPropertyBlobHandle("attachment", blobHandle)
        }

        val doc = builder.build()
        val lines = buildList {
            add("maxIndexedProperties=${GenericDocument.getMaxIndexedProperties()}")
            add("ttlMillis=${doc.ttlMillis}, rawTitle=${doc.getProperty("title")}")
            add("boolean=${doc.getPropertyBoolean("pinned")} (len=${doc.getPropertyBooleanArray("pinned")?.size ?: 0})")
            add("double=${doc.getPropertyDouble("weight")} (len=${doc.getPropertyDoubleArray("weight")?.size ?: 0})")
            add("bytesLen=${doc.getPropertyBytes("rawDigest")?.size ?: 0} (arrLen=${doc.getPropertyBytesArray("rawDigest")?.size ?: 0})")
            add("long=${doc.getPropertyLong("priority")} (arrLen=${doc.getPropertyLongArray("priority")?.size ?: 0})")
            add("stringArr=${doc.getPropertyStringArray("title")?.joinToString()}")
            add("childDoc=${doc.getPropertyDocument("child")?.id} (arrLen=${doc.getPropertyDocumentArray("child")?.size ?: 0})")
            add("clearedTempTag=${doc.getProperty("tempTag")}")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val qid1 = DocumentIdUtil.createQualifiedId(context.packageName, AppSearchAiManager.DATABASE_NAME, doc)
                val qid2 = DocumentIdUtil.createQualifiedId(
                    context.packageName,
                    AppSearchAiManager.DATABASE_NAME,
                    doc.namespace,
                    doc.id,
                )
                add("qualifiedId(doc)=$qid1")
                add("qualifiedId(parts)=$qid2")
            }
            if (Build.VERSION.SDK_INT >= 36) {
                val emb = doc.getPropertyEmbedding("embedding")
                val embArr = doc.getPropertyEmbeddingArray("embedding")
                val blob = doc.getPropertyBlobHandle("attachment")
                val blobArr = doc.getPropertyBlobHandleArray("attachment")
                add("embedding=${emb?.modelSignature} dims=${emb?.values?.size ?: 0} (arr=${embArr?.size ?: 0})")
                add("blobHandle=${blob?.namespace}/${blob?.databaseName} (arr=${blobArr?.size ?: 0})")
            }
        }
        return Result.success(lines.joinToString("\n"))
    }

    /**
     * Exercises [SetSchemaRequest], [GetSchemaResponse], [Migrator], [SchemaVisibilityConfig] (API 35+),
     * [AppSearchSchema.EmbeddingPropertyConfig] (API 36+), and `addParentType` (API 34+).
     */
    suspend fun runSchemaMigrationAndVisibilityLab(
        session: AppSearchSession?,
    ): Result<SchemaLabSnapshot> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Result.failure(UnsupportedOperationException("AppSearch requires API 31+"))
        }
        val activeSession = session
            ?: return Result.failure(IllegalStateException("Initialize AppSearchSession first"))
        return runSchemaMigrationAndVisibilityLabApi31(activeSession)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun runSchemaMigrationAndVisibilityLabApi31(
        session: AppSearchSession,
    ): Result<SchemaLabSnapshot> {
        val baseSchema = AppSearchSchema.Builder("BaseItem")
            .addProperty(
                AppSearchSchema.StringPropertyConfig.Builder("title")
                    .setCardinality(AppSearchSchema.PropertyConfig.CARDINALITY_REQUIRED)
                    .setTokenizerType(AppSearchSchema.StringPropertyConfig.TOKENIZER_TYPE_PLAIN)
                    .setIndexingType(AppSearchSchema.StringPropertyConfig.INDEXING_TYPE_PREFIXES)
                    .build(),
            )
            .build()

        val noteBuilder = AppSearchSchema.Builder(AppSearchAiManager.SCHEMA_TYPE_NOTE)
            .addProperty(
                AppSearchSchema.StringPropertyConfig.Builder("title")
                    .setCardinality(AppSearchSchema.PropertyConfig.CARDINALITY_REQUIRED)
                    .setTokenizerType(AppSearchSchema.StringPropertyConfig.TOKENIZER_TYPE_PLAIN)
                    .setIndexingType(AppSearchSchema.StringPropertyConfig.INDEXING_TYPE_PREFIXES)
                    .build(),
            )
            .addProperty(
                AppSearchSchema.StringPropertyConfig.Builder("body")
                    .setCardinality(AppSearchSchema.PropertyConfig.CARDINALITY_OPTIONAL)
                    .setTokenizerType(AppSearchSchema.StringPropertyConfig.TOKENIZER_TYPE_PLAIN)
                    .setIndexingType(AppSearchSchema.StringPropertyConfig.INDEXING_TYPE_PREFIXES)
                    .build(),
            )
            .addProperty(
                AppSearchSchema.StringPropertyConfig.Builder("category")
                    .setCardinality(AppSearchSchema.PropertyConfig.CARDINALITY_OPTIONAL)
                    .setTokenizerType(AppSearchSchema.StringPropertyConfig.TOKENIZER_TYPE_PLAIN)
                    .setIndexingType(AppSearchSchema.StringPropertyConfig.INDEXING_TYPE_EXACT_TERMS)
                    .build(),
            )
            .addProperty(
                AppSearchSchema.LongPropertyConfig.Builder("priority")
                    .setCardinality(AppSearchSchema.PropertyConfig.CARDINALITY_OPTIONAL)
                    .setIndexingType(AppSearchSchema.LongPropertyConfig.INDEXING_TYPE_RANGE)
                    .build(),
            )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            noteBuilder.addParentType("BaseItem")
        }
        if (Build.VERSION.SDK_INT >= 36) {
            noteBuilder.addProperty(
                AppSearchSchema.EmbeddingPropertyConfig.Builder("embedding")
                    .setCardinality(AppSearchSchema.PropertyConfig.CARDINALITY_OPTIONAL)
                    .setIndexingType(AppSearchSchema.EmbeddingPropertyConfig.INDEXING_TYPE_SIMILARITY)
                    .setQuantizationType(AppSearchSchema.EmbeddingPropertyConfig.QUANTIZATION_TYPE_8_BIT)
                    .build(),
            )
        }

        val migrator = object : Migrator() {
            override fun shouldMigrate(currentVersion: Int, finalVersion: Int): Boolean =
                currentVersion != finalVersion

            override fun onUpgrade(
                currentVersion: Int,
                finalVersion: Int,
                document: GenericDocument,
            ): GenericDocument = GenericDocument.Builder<GenericDocument.Builder<*>>(document)
                .setPropertyString("category", document.getPropertyString("category") ?: "migrated")
                .build()

            override fun onDowngrade(
                currentVersion: Int,
                finalVersion: Int,
                document: GenericDocument,
            ): GenericDocument = document
        }

        val selfPkgId = PackageIdentifier(context.packageName, sha256(context.packageName))
        val requestBuilder = SetSchemaRequest.Builder()
            .addSchemas(baseSchema, noteBuilder.build())
            .setVersion(2)
            .setForceOverride(true)
            .setMigrator(AppSearchAiManager.SCHEMA_TYPE_NOTE, migrator)
            .setSchemaTypeDisplayedBySystem("BaseItem", false)
            .setSchemaTypeVisibilityForPackage(AppSearchAiManager.SCHEMA_TYPE_NOTE, true, selfPkgId)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestBuilder.addRequiredPermissionsForSchemaTypeVisibility(
                AppSearchAiManager.SCHEMA_TYPE_NOTE,
                setOf(SetSchemaRequest.READ_CONTACTS),
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            requestBuilder.setPubliclyVisibleSchema("BaseItem", selfPkgId)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val visConfig = SchemaVisibilityConfig.Builder()
                .addAllowedPackage(selfPkgId)
                .addRequiredPermissions(setOf(SetSchemaRequest.READ_ASSISTANT_APP_SEARCH_DATA))
                .setPubliclyVisibleTargetPackage(selfPkgId)
                .build()
            requestBuilder.addSchemaTypeVisibleToConfig(AppSearchAiManager.SCHEMA_TYPE_NOTE, visConfig)
        }

        val request = requestBuilder.build()
        val setResult = suspendCancellableCoroutine<AppSearchResult<SetSchemaResponse>> { cont ->
            session.setSchema(request, executor, executor) { res ->
                if (cont.isActive) cont.resume(res)
            }
        }
        if (!setResult.isSuccess) {
            return Result.failure(
                AppSearchException(
                    setResult.resultCode,
                    setResult.errorMessage ?: "setSchema failed",
                ),
            )
        }

        val getSchemaRes = suspendCancellableCoroutine<AppSearchResult<GetSchemaResponse>> { cont ->
            session.getSchema(executor) { res ->
                if (cont.isActive) cont.resume(res)
            }
        }
        val response = getSchemaRes.resultValue
        val summaryLines = buildList {
            add("request.forceOverride=${request.isForceOverride}, migrators=${request.migrators.keys}")
            add("request.notDisplayedBySystem=${request.schemasNotDisplayedBySystem}")
            add("request.visibleToPackages=${request.schemasVisibleToPackages.keys}")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add("request.requiredPerms=${request.requiredPermissionsForSchemaTypeVisibility}")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                add("request.publiclyVisible=${request.publiclyVisibleSchemas.keys}")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                add("request.visibleToConfigs=${request.schemasVisibleToConfigs.keys}")
            }
            if (response != null) {
                add("response.version=${response.version}, schemas=${response.schemas.map { it.schemaType }}")
                add("response.notDisplayedBySystem=${response.schemaTypesNotDisplayedBySystem}")
                add("response.visibleToPackages=${response.schemaTypesVisibleToPackages.keys}")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add("response.requiredPerms=${response.requiredPermissionsForSchemaTypeVisibility}")
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    add("response.publiclyVisible=${response.publiclyVisibleSchemas.keys}")
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    add("response.visibleToConfigs=${response.schemaTypesVisibleToConfigs.keys}")
                }
                // Exercise GetSchemaResponse.Builder copy/clear
                val builtCopy = GetSchemaResponse.Builder(response)
                    .setVersion(response.version)
                    .build()
                add("builtCopy.schemas=${builtCopy.schemas.size}")
            }
        }

        return Result.success(
            SchemaLabSnapshot(
                schemaVersion = response?.version ?: request.version,
                schemaTypes = response?.schemas?.map { it.schemaType }?.sorted() ?: emptyList(),
                migratorsCount = request.migrators.size,
                hiddenFromSystemCount = request.schemasNotDisplayedBySystem.size,
                visibilitySummary = summaryLines.joinToString("\n"),
            ),
        )
    }

    /**
     * Registers an [ObserverCallback] on [GlobalSearchSession] (API 33+) for [DocumentChangeInfo]
     * and [SchemaChangeInfo] events.
     */
    fun registerDocumentObserver(
        globalSession: GlobalSearchSession?,
        onEvent: (String) -> Unit,
    ): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return Result.failure(UnsupportedOperationException("ObserverCallback requires API 33+"))
        }
        val session = globalSession
            ?: return Result.failure(IllegalStateException("GlobalSearchSession unavailable; initialize session first"))
        return registerDocumentObserverApi33(session, onEvent)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun registerDocumentObserverApi33(
        globalSession: GlobalSearchSession,
        onEvent: (String) -> Unit,
    ): Result<String> {
        activeObserver?.let { prev ->
            runCatching { globalSession.unregisterObserverCallback(context.packageName, prev) }
        }
        val spec = ObserverSpec.Builder()
            .addFilterSchemas(AppSearchAiManager.SCHEMA_TYPE_NOTE)
            .addFilterSchemas(listOf("BaseItem"))
            .build()
        val callback = object : ObserverCallback {
            override fun onDocumentChanged(info: DocumentChangeInfo) {
                onEvent(
                    "DOC_CHANGED pkg=${info.packageName} db=${info.databaseName} " +
                        "ns=${info.namespace} schema=${info.schemaName} ids=${info.changedDocumentIds}",
                )
            }

            override fun onSchemaChanged(info: SchemaChangeInfo) {
                onEvent(
                    "SCHEMA_CHANGED pkg=${info.packageName} db=${info.databaseName} " +
                        "schemas=${info.changedSchemaNames}",
                )
            }
        }
        return try {
            globalSession.registerObserverCallback(context.packageName, spec, executor, callback)
            activeObserver = callback
            Result.success("Observer registered for schemas=${spec.filterSchemas}")
        } catch (e: AppSearchException) {
            Result.failure(IllegalStateException("AppSearchException(${e.resultCode}): ${e.message}", e))
        } catch (e: SecurityException) {
            Result.failure(e)
        }
    }

    /**
     * Unregisters the active [ObserverCallback] from [GlobalSearchSession] (API 33+).
     */
    fun unregisterDocumentObserver(globalSession: GlobalSearchSession?): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return Result.failure(UnsupportedOperationException("ObserverCallback requires API 33+"))
        }
        val observer = activeObserver
            ?: return Result.success("No active observer to unregister")
        val session = globalSession
            ?: return Result.failure(IllegalStateException("GlobalSearchSession unavailable"))
        return try {
            session.unregisterObserverCallback(context.packageName, observer)
            activeObserver = null
            Result.success("Observer unregistered")
        } catch (e: AppSearchException) {
            Result.failure(IllegalStateException("AppSearchException(${e.resultCode}): ${e.message}", e))
        }
    }

    /**
     * Executes an API 36 [AppSearchBlobHandle] write -> commit -> setBlobVisibility -> read -> remove cycle.
     */
    suspend fun runBlobLifecycleLab(
        session: AppSearchSession?,
        payloadText: String,
    ): Result<BlobLabSnapshot> {
        if (Build.VERSION.SDK_INT < 36) {
            return Result.failure(UnsupportedOperationException("AppSearch Blob APIs require Android 16 (API 36)"))
        }
        val activeSession = session
            ?: return Result.failure(IllegalStateException("Initialize AppSearchSession first"))
        return runBlobLifecycleLabApi36(activeSession, payloadText)
    }

    @RequiresApi(36)
    private suspend fun runBlobLifecycleLabApi36(
        session: AppSearchSession,
        payloadText: String,
    ): Result<BlobLabSnapshot> {
        val bytes = payloadText.toByteArray(Charsets.UTF_8)
        val digest = sha256(payloadText)
        val hexDigest = digest.joinToString("") { "%02x".format(it) }
        val handle = AppSearchBlobHandle.createWithSha256(
            digest,
            context.packageName,
            AppSearchAiManager.DATABASE_NAME,
            AppSearchAiManager.NAMESPACE_NOTES,
        )

        val writeRes = suspendCancellableCoroutine<AppSearchResult<OpenBlobForWriteResponse>> { cont ->
            session.openBlobForWrite(setOf(handle), executor) { res ->
                if (cont.isActive) cont.resume(res)
            }
        }
        if (!writeRes.isSuccess || writeRes.resultValue == null) {
            return Result.failure(IllegalStateException("openBlobForWrite failed: ${writeRes.errorMessage}"))
        }
        writeRes.resultValue!!.use { resp ->
            val pfd = resp.result.successes[handle]
                ?: return Result.failure(IllegalStateException("No write PFD for handle"))
            ParcelFileDescriptor.AutoCloseOutputStream(pfd).use { out ->
                out.write(bytes)
                out.flush()
            }
        }

        val commitRes = suspendCancellableCoroutine<AppSearchResult<CommitBlobResponse>> { cont ->
            session.commitBlob(setOf(handle), executor) { res ->
                if (cont.isActive) cont.resume(res)
            }
        }
        if (!commitRes.isSuccess) {
            return Result.failure(IllegalStateException("commitBlob failed: ${commitRes.errorMessage}"))
        }

        val visReq = SetBlobVisibilityRequest.Builder()
            .setNamespaceDisplayedBySystem(AppSearchAiManager.NAMESPACE_NOTES, true)
            .build()
        suspendCancellableCoroutine<AppSearchResult<Void>> { cont ->
            session.setBlobVisibility(visReq, executor) { res ->
                if (cont.isActive) cont.resume(res)
            }
        }

        val readRes = suspendCancellableCoroutine<AppSearchResult<OpenBlobForReadResponse>> { cont ->
            session.openBlobForRead(setOf(handle), executor) { res ->
                if (cont.isActive) cont.resume(res)
            }
        }
        var readBack = ""
        if (readRes.isSuccess && readRes.resultValue != null) {
            readRes.resultValue!!.use { resp ->
                val pfd = resp.result.successes[handle]
                if (pfd != null) {
                    readBack = ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().use { it.readText() }
                }
            }
        }

        // Clean up blob handle via removeBlob
        val removeRes = suspendCancellableCoroutine<AppSearchResult<RemoveBlobResponse>> { cont ->
            session.removeBlob(setOf(handle), executor) { res ->
                if (cont.isActive) cont.resume(res)
            }
        }

        return Result.success(
            BlobLabSnapshot(
                sha256Hex = hexDigest.take(24) + "...",
                namespace = handle.namespace,
                writtenBytes = bytes.size,
                readBackText = readBack,
                status = if (removeRes.isSuccess) "Wrote, committed, read & cleaned up" else "Committed & read (cleanup=${removeRes.resultCode})",
            ),
        )
    }

    /**
     * Probes [AppSearchManager.createEnterpriseGlobalSearchSession] (API 35+) and inspects
     * [EnterpriseGlobalSearchSession] availability on this profile.
     */
    suspend fun probeEnterpriseGlobalSearchSession(): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return Result.failure(UnsupportedOperationException("EnterpriseGlobalSearchSession requires API 35+"))
        }
        return probeEnterpriseGlobalSearchSessionApi35()
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private suspend fun probeEnterpriseGlobalSearchSessionApi35(): Result<String> {
        val manager = context.getSystemService(AppSearchManager::class.java)
            ?: return Result.failure(IllegalStateException("AppSearchManager unavailable"))
        val res = suspendCancellableCoroutine<AppSearchResult<EnterpriseGlobalSearchSession>> { cont ->
            manager.createEnterpriseGlobalSearchSession(executor) { r ->
                if (cont.isActive) cont.resume(r)
            }
        }
        if (!res.isSuccess || res.resultValue == null) {
            return Result.success(
                "EnterpriseGlobalSearchSession unavailable (code=${res.resultCode}): ${res.errorMessage ?: "requires managed/work profile"}",
            )
        }
        val enterprise = res.resultValue!!
        val searchResults = enterprise.search("", SearchSpec.Builder().setResultCountPerPage(5).build())
        val page = try {
            suspendCancellableCoroutine<AppSearchResult<List<SearchResult>>> { cont ->
                searchResults.getNextPage(executor) { r ->
                    if (cont.isActive) cont.resume(r)
                }
            }
        } finally {
            searchResults.close()
        }
        return Result.success(
            "EnterpriseGlobalSearchSession ready: searchSuccess=${page.isSuccess}, count=${page.resultValue?.size ?: 0}",
        )
    }

    /**
     * Inspects [AppSearchException], [AppSearchResult] factory methods, and [SearchSuggestionSpec]
     * configuration (API 33+).
     */
    fun inspectExceptionsAndSuggestionSpec(prefix: String): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return "AppSearchException requires API 31+"
        }
        val ex = AppSearchException(
            AppSearchResult.RESULT_INVALID_ARGUMENT,
            "Sample diagnostic exception",
            IllegalArgumentException("root cause"),
        )
        val fromEx: AppSearchResult<Void> = ex.toAppSearchResult()
        val okRes = AppSearchResult.newSuccessfulResult("ok")
        val errRes = AppSearchResult.newFailedResult<String>(AppSearchResult.RESULT_DENIED, "denied")
        val lines = mutableListOf(
            "AppSearchException.resultCode=${ex.resultCode}, toResult.isSuccess=${fromEx.isSuccess}",
            "newSuccessfulResult=${okRes.isSuccess}, newFailedResult=${errRes.resultCode}",
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val sugBuilder = SearchSuggestionSpec.Builder(5)
                .addFilterNamespaces(AppSearchAiManager.NAMESPACE_NOTES)
                .addFilterSchemas(AppSearchAiManager.SCHEMA_TYPE_NOTE)
                .addFilterDocumentIds(AppSearchAiManager.NAMESPACE_NOTES, "note-appsearch-1")
                .setRankingStrategy(SearchSuggestionSpec.SUGGESTION_RANKING_STRATEGY_TERM_FREQUENCY)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                sugBuilder
                    .addFilterProperties(AppSearchAiManager.SCHEMA_TYPE_NOTE, listOf("title"))
                    .addFilterPropertyPaths(
                        AppSearchAiManager.SCHEMA_TYPE_NOTE,
                        listOf(PropertyPath("body")),
                    )
                    .addSearchStringParameters(prefix.ifBlank { "app" })
            }
            val sugSpec = sugBuilder.build()
            lines += "SuggestionSpec: max=${sugSpec.maximumResultCount}, strategy=${sugSpec.rankingStrategy}, " +
                "ns=${sugSpec.filterNamespaces}, schemas=${sugSpec.filterSchemas}, docIds=${sugSpec.filterDocumentIds}"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                lines += "SuggestionSpec(35+): filterProps=${sugSpec.filterProperties}, params=${sugSpec.searchStringParameters}"
            }
        }
        return lines.joinToString("\n")
    }

    /**
     * Exercises [SearchSpec.Builder] `clear*` reset methods (API 35+/36+) and [PropertyPath]
     * / [PropertyPath.PathSegment] inspection (API 33+).
     */
    fun inspectSearchSpecClearAndPropertyPath(rawPath: String): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return "SearchSpec.Builder & PropertyPath require API 31+"
        }
        val lines = mutableListOf<String>()
        val builder = SearchSpec.Builder()
            .addFilterDocumentIds("doc-1")
            .addFilterNamespaces(AppSearchAiManager.NAMESPACE_NOTES)
            .addFilterPackageNames(context.packageName)
            .addFilterSchemas(AppSearchAiManager.SCHEMA_TYPE_NOTE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            builder.addFilterProperties(AppSearchAiManager.SCHEMA_TYPE_NOTE, listOf("title"))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            builder
                .addInformationalRankingExpressions("this.documentScore()")
                .clearFilterDocumentIds()
                .clearFilterNamespaces()
                .clearFilterPackageNames()
                .clearFilterSchemas()
                .clearFilterProperties()
                .clearInformationalRankingExpressions()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            builder
                .addEmbeddingParameters(EmbeddingVector(floatArrayOf(0.5f, 0.5f), "demo-model"))
                .clearEmbeddingParameters()
        }
        val clearedSpec = builder.build()
        lines += "Cleared SearchSpec: docIds=${clearedSpec.filterDocumentIds.size}, " +
            "ns=${clearedSpec.filterNamespaces.size}, pkgs=${clearedSpec.filterPackageNames.size}, " +
            "schemas=${clearedSpec.filterSchemas.size}"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            lines += "Cleared (35+): filterProps=${clearedSpec.filterProperties.size}, " +
                "infoRanking=${clearedSpec.informationalRankingExpressions.size}"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            lines += "Cleared (36+): embeddings=${clearedSpec.embeddingParameters.size}"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val cleanPath = rawPath.trim().ifEmpty { "notes[0].author.email" }
            val parsedResult = runCatching { PropertyPath(cleanPath) }
            parsedResult.onSuccess { path ->
                val segments = (0 until path.size()).map { idx ->
                    val seg = path.get(idx)
                    "${seg.propertyName}[${seg.propertyIndex}]"
                }
                val manual = PropertyPath(
                    listOf(
                        PropertyPath.PathSegment.create("notes", 0),
                        PropertyPath.PathSegment.create("author"),
                    )
                )
                lines += "PropertyPath('$path'): size=${path.size()}, segments=$segments"
                lines += "Manual PathSegment('$manual'): equalsParsed=${manual == path}, hash=${manual.hashCode()}"
            }.onFailure { err ->
                lines += "PropertyPath parse error for '$cleanPath': ${err.message}"
            }
        } else {
            lines += "PropertyPath requires API 33+"
        }
        return lines.joinToString("\n")
    }

    /**
     * Exercises [SetSchemaResponse.Builder] and [GetSchemaResponse.Builder] construction,
     * [SetSchemaResponse.MigrationFailure], and `clear*` builder reset methods.
     */
    fun inspectSchemaResponseBuilders(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return "SetSchemaResponse.Builder & GetSchemaResponse.Builder require API 31+"
        }
        val failure = SetSchemaResponse.MigrationFailure(
            AppSearchAiManager.NAMESPACE_NOTES,
            "note-legacy-1",
            AppSearchAiManager.SCHEMA_TYPE_NOTE,
            AppSearchResult.newFailedResult<Void>(AppSearchResult.RESULT_INVALID_SCHEMA, "sample mismatch"),
        )
        val setResp = SetSchemaResponse.Builder()
            .addDeletedType("LegacyTag")
            .addDeletedTypes(listOf("LegacyFolder"))
            .addIncompatibleType("LegacyIndex")
            .addIncompatibleTypes(listOf("LegacyBlob"))
            .addMigratedType(AppSearchAiManager.SCHEMA_TYPE_NOTE)
            .addMigratedTypes(listOf("BaseItem"))
            .addMigrationFailure(failure)
            .addMigrationFailures(emptyList())
            .build()

        val selfPkg = PackageIdentifier(context.packageName, sha256(context.packageName))
        val getBuilder = GetSchemaResponse.Builder()
            .setVersion(3)
            .addSchema(AppSearchSchema.Builder(AppSearchAiManager.SCHEMA_TYPE_NOTE).build())
            .addSchemaTypeNotDisplayedBySystem("HiddenSchema")
            .setSchemaTypeVisibleToPackages(AppSearchAiManager.SCHEMA_TYPE_NOTE, setOf(selfPkg))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getBuilder.setRequiredPermissionsForSchemaTypeVisibility(
                AppSearchAiManager.SCHEMA_TYPE_NOTE,
                setOf(setOf(SetSchemaRequest.READ_CONTACTS)),
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            getBuilder.setPubliclyVisibleSchema(AppSearchAiManager.SCHEMA_TYPE_NOTE, selfPkg)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val visConfig = SchemaVisibilityConfig.Builder()
                .addAllowedPackage(selfPkg)
                .build()
            getBuilder.setSchemaTypeVisibleToConfigs(AppSearchAiManager.SCHEMA_TYPE_NOTE, setOf(visConfig))
        }
        val initialGetResp = getBuilder.build()

        val clearedBuilder = GetSchemaResponse.Builder(initialGetResp)
            .clearSchemaTypeNotDisplayedBySystem("HiddenSchema")
            .clearSchemaTypeVisibleToPackages(AppSearchAiManager.SCHEMA_TYPE_NOTE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clearedBuilder.clearRequiredPermissionsForSchemaTypeVisibility(AppSearchAiManager.SCHEMA_TYPE_NOTE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            clearedBuilder.clearPubliclyVisibleSchema(AppSearchAiManager.SCHEMA_TYPE_NOTE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            clearedBuilder.clearSchemaTypeVisibleToConfigs(AppSearchAiManager.SCHEMA_TYPE_NOTE)
        }
        val clearedGetResp = clearedBuilder.clearSchemas().build()

        return buildString {
            appendLine("SetSchemaResponse: deleted=${setResp.deletedTypes}, incompatible=${setResp.incompatibleTypes}")
            appendLine("SetSchemaResponse: migrated=${setResp.migratedTypes}, failures=${setResp.migrationFailures.size} (${failure.schemaType}/${failure.documentId})")
            appendLine("GetSchemaResponse(initial): v=${initialGetResp.version}, schemas=${initialGetResp.schemas.map { it.schemaType }}, hidden=${initialGetResp.schemaTypesNotDisplayedBySystem}")
            append("GetSchemaResponse(cleared): schemas=${clearedGetResp.schemas.size}, hidden=${clearedGetResp.schemaTypesNotDisplayedBySystem.size}")
        }
    }

    private fun sha256(input: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
}
