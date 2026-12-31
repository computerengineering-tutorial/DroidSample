package com.example.droidsample.identity

import android.app.PendingIntent
import android.app.assist.AssistStructure
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.CustomDescription
import android.service.autofill.Dataset
import android.service.autofill.Field
import android.service.autofill.FillCallback
import android.service.autofill.FillContext
import android.service.autofill.FillEventHistory
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.InlinePresentation
import android.service.autofill.Presentations
import android.service.autofill.SaveCallback
import android.service.autofill.SaveInfo
import android.service.autofill.SaveRequest
import android.service.autofill.SavedDatasetsInfo
import android.service.autofill.SavedDatasetsInfoCallback
import android.service.autofill.UserData
import android.util.Size
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import android.widget.inline.InlineContentView
import android.widget.inline.InlinePresentationSpec
import androidx.annotation.RequiresApi

/**
 * Sample [AutofillService] (API 26+) demonstrating `FillRequest` traversal, `Dataset` &
 * `SaveInfo` construction, inline keyboard suggestions (API 30+), and `FillEventHistory` inspection.
 */
@RequiresApi(Build.VERSION_CODES.O)
class AppAutofillService : AutofillService() {

    @Volatile
    private var lastSessionEventCount: Int = 0

    /**
     * Called when the system binds to this [AutofillService].
     */
    override fun onConnected() {
        super.onConnected()
    }

    /**
     * Called when the system unbinds from this [AutofillService].
     */
    override fun onDisconnected() {
        super.onDisconnected()
    }

    /**
     * Handles an autofill [FillRequest] and builds a [FillResponse] with sample datasets and [SaveInfo].
     */
    override fun onFillRequest(
        request: FillRequest,
        cancellationSignal: CancellationSignal,
        callback: FillCallback,
    ) {
        if (cancellationSignal.isCanceled) return

        val contexts: List<FillContext> = request.fillContexts
        val latestStructure = contexts.lastOrNull()?.structure
        if (latestStructure == null) {
            callback.onSuccess(null)
            return
        }

        val parsedIds = collectAutofillIds(latestStructure)
        val usernameId = parsedIds.first
        val passwordId = parsedIds.second
        if (usernameId == null && passwordId == null) {
            callback.onSuccess(null)
            return
        }

        val flags = request.flags
        val isManual = (flags and FillRequest.FLAG_MANUAL_REQUEST) != 0
        val isCompat = (flags and FillRequest.FLAG_COMPATIBILITY_MODE_REQUEST) != 0
        val supportsDialog = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val hintsSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            request.hints.joinToString(",")
        } else {
            ""
        }

        val clientState = Bundle(request.clientState ?: Bundle()).apply {
            putInt("request_id", request.id)
            putBoolean("manual", isManual)
            putBoolean("compat", isCompat)
            putBoolean("supports_dialog", supportsDialog)
            putString("hints", hintsSummary)
            putInt("history_events", lastSessionEventCount)
        }

        val inlinePresentation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val inlineReq = request.inlineSuggestionsRequest
            val spec = inlineReq?.inlinePresentationSpecs?.firstOrNull()
                ?: buildInlinePresentationSpec()
            buildSampleInlinePresentation(this, "demo@droidsample.dev", spec)
        } else {
            null
        }

        val dataset = buildSampleDataset(
            usernameId = usernameId,
            passwordId = passwordId,
            inlinePresentation = inlinePresentation,
        )

        val responseBuilder = FillResponse.Builder()
            .addDataset(dataset)
            .setClientState(clientState)
            .setFlags(FillResponse.FLAG_TRACK_CONTEXT_COMMITED)

        val requiredIds = listOfNotNull(usernameId, passwordId).toTypedArray()
        if (requiredIds.isNotEmpty()) {
            val saveBuilder = SaveInfo.Builder(
                SaveInfo.SAVE_DATA_TYPE_USERNAME or SaveInfo.SAVE_DATA_TYPE_PASSWORD,
                requiredIds,
            )
                .setDescription("Save credentials to DroidSample")
                .setFlags(SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE)
                .setOptionalIds(requiredIds)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                saveBuilder.setPositiveAction(SaveInfo.POSITIVE_BUTTON_STYLE_SAVE)
            }
            usernameId?.let { saveBuilder.setTriggerId(it) }
            val negIntent = PendingIntent.getActivity(
                this,
                0,
                Intent().setPackage(packageName),
                PendingIntent.FLAG_IMMUTABLE,
            ).intentSender
            saveBuilder.setNegativeAction(SaveInfo.NEGATIVE_BUTTON_STYLE_CANCEL, negIntent)
            val customDesc = CustomDescription.Builder(
                RemoteViews(packageName, android.R.layout.simple_list_item_1)
            ).build()
            saveBuilder.setCustomDescription(customDesc)
            responseBuilder.setSaveInfo(saveBuilder.build())
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val userData = UserData.Builder("droidsample-userdata", "demo@droidsample.dev", "email")
                .add("DroidSample", "org")
                .build()
            responseBuilder.setUserData(userData)
            usernameId?.let { responseBuilder.setFieldClassificationIds(it) }
        }
        passwordId?.let { responseBuilder.setIgnoredIds(it) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && usernameId != null) {
            responseBuilder.setFillDialogTriggerIds(usernameId)
        }

        callback.onSuccess(responseBuilder.build())
    }

    /**
     * Handles an autofill [SaveRequest] when the user confirms saving entered credentials.
     */
    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        val contexts = request.fillContexts
        val datasetIds = request.datasetIds
        val state = request.clientState
        val summary = Triple(contexts.size, datasetIds?.size ?: 0, state?.size() ?: 0)
        check(summary.first >= 0)
        callback.onSuccess()
    }

    /**
     * Reports saved dataset counts to the system Settings UI (API 31+).
     */
    @RequiresApi(Build.VERSION_CODES.S)
    override fun onSavedDatasetsInfoRequest(callback: SavedDatasetsInfoCallback) {
        callback.onSuccess(setOf(SavedDatasetsInfo(SavedDatasetsInfo.TYPE_PASSWORDS, 1)))
    }

    /**
     * Invoked when an autofill session is destroyed with the session's [FillEventHistory] (API 28+).
     */
    @RequiresApi(Build.VERSION_CODES.P)
    override fun onSessionDestroyed(history: FillEventHistory?) {
        super.onSessionDestroyed(history)
        lastSessionEventCount = history?.events?.size ?: 0
    }

    private fun buildSampleDataset(
        usernameId: AutofillId?,
        passwordId: AutofillId?,
        inlinePresentation: InlinePresentation?,
    ): Dataset {
        val presentation = RemoteViews(packageName, android.R.layout.simple_list_item_1).apply {
            setTextViewText(android.R.id.text1, "demo@droidsample.dev")
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val presBuilder = Presentations.Builder().setMenuPresentation(presentation)
            if (inlinePresentation != null) {
                presBuilder.setInlinePresentation(inlinePresentation)
            }
            val presentations = presBuilder.build()
            Dataset.Builder(presentations).also { b ->
                usernameId?.let { id ->
                    b.setField(
                        id,
                        Field.Builder()
                            .setValue(AutofillValue.forText("demo@droidsample.dev"))
                            .setPresentations(presentations)
                            .build(),
                    )
                }
                passwordId?.let { id ->
                    b.setField(
                        id,
                        Field.Builder()
                            .setValue(AutofillValue.forText("demo-pass-123"))
                            .setPresentations(presentations)
                            .build(),
                    )
                }
            }
        } else {
            buildLegacyDatasetBuilder(usernameId, passwordId, presentation, inlinePresentation)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setId("droidsample-demo-dataset")
        }
        return builder.build()
    }

    @Suppress("DEPRECATION")
    private fun buildLegacyDatasetBuilder(
        usernameId: AutofillId?,
        passwordId: AutofillId?,
        presentation: RemoteViews,
        inlinePresentation: InlinePresentation?,
    ): Dataset.Builder = Dataset.Builder(presentation).also { b ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && inlinePresentation != null) {
            usernameId?.let {
                b.setValue(it, AutofillValue.forText("demo@droidsample.dev"), presentation, inlinePresentation)
            }
            passwordId?.let {
                b.setValue(it, AutofillValue.forText("demo-pass-123"), presentation, inlinePresentation)
            }
        } else {
            usernameId?.let { b.setValue(it, AutofillValue.forText("demo@droidsample.dev")) }
            passwordId?.let { b.setValue(it, AutofillValue.forText("demo-pass-123")) }
        }
    }

    private fun collectAutofillIds(structure: AssistStructure): Pair<AutofillId?, AutofillId?> {
        var usernameId: AutofillId? = null
        var passwordId: AutofillId? = null
        fun traverse(node: AssistStructure.ViewNode) {
            val hints = node.autofillHints
            val id = node.autofillId
            if (id != null && hints != null) {
                if (hints.any { it.contains("username", ignoreCase = true) || it.contains("email", ignoreCase = true) }) {
                    if (usernameId == null) usernameId = id
                }
                if (hints.any { it.contains("password", ignoreCase = true) }) {
                    if (passwordId == null) passwordId = id
                }
            }
            for (i in 0 until node.childCount) {
                traverse(node.getChildAt(i))
            }
        }
        for (i in 0 until structure.windowNodeCount) {
            traverse(structure.getWindowNodeAt(i).rootViewNode)
        }
        return usernameId to passwordId
    }

    companion object {
        /**
         * Returns the [ComponentName] for [AppAutofillService].
         */
        fun componentName(context: Context): ComponentName =
            ComponentName(context.applicationContext, AppAutofillService::class.java)

        /**
         * Builds a sample [InlinePresentationSpec] (API 30+) for inline autofill chips.
         */
        @RequiresApi(Build.VERSION_CODES.R)
        fun buildInlinePresentationSpec(): InlinePresentationSpec =
            InlinePresentationSpec.Builder(Size(120, 48), Size(480, 96))
                .setStyle(Bundle())
                .build()

        /**
         * Builds a sample [InlinePresentation] (API 30+) from an [android.app.slice.Slice] and [InlinePresentationSpec].
         */
        @RequiresApi(Build.VERSION_CODES.R)
        fun buildSampleInlinePresentation(
            context: Context,
            label: String,
            spec: InlinePresentationSpec = buildInlinePresentationSpec(),
        ): InlinePresentation {
            val pendingIntent = PendingIntent.getActivity(
                context,
                label.hashCode(),
                Intent().setPackage(context.packageName),
                PendingIntent.FLAG_IMMUTABLE,
            )
            @Suppress("DEPRECATION")
            val slice = android.app.slice.Slice.Builder(
                Uri.parse("content://${context.packageName}/autofill/inline"),
                null,
            )
                .addText(label, null, listOf("title"))
                .addAction(
                    pendingIntent,
                    android.app.slice.Slice.Builder(
                        Uri.parse("content://${context.packageName}/autofill/act"),
                        null,
                    ).build(),
                    null,
                )
                .build()
            return InlinePresentation(slice, spec, false)
        }

        /**
         * Configures an [InlineContentView] (API 30+) z-ordering, clip bounds, and inspects its [android.view.SurfaceControl].
         */
        @RequiresApi(Build.VERSION_CODES.R)
        fun configureInlineContentView(
            view: InlineContentView?,
            zOrderedOnTop: Boolean,
            clipBounds: Rect? = null,
        ): Boolean {
            if (view == null) return false
            view.setZOrderedOnTop(zOrderedOnTop)
            view.clipBounds = clipBounds
            val hasSurface = view.surfaceControl != null
            return view.isZOrderedOnTop && hasSurface
        }

        /**
         * Returns metadata key-value pairs describing [AppAutofillService] capabilities.
         */
        fun describeCapabilities(context: Context): List<Pair<String, String>> = listOf(
            "Component" to componentName(context).flattenToShortString(),
            "Service Interface" to SERVICE_INTERFACE,
            "Meta-Data Key" to SERVICE_META_DATA,
            "Inline Support" to if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "API 30+ InlinePresentationSpec" else "Requires API 30+",
        )
    }
}
