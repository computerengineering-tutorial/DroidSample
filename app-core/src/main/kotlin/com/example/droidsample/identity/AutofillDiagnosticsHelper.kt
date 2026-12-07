package com.example.droidsample.identity

import android.content.Context
import android.icu.text.DateFormat
import android.os.Build
import android.service.assist.classification.FieldClassification
import android.service.autofill.BatchUpdates
import android.service.autofill.CharSequenceTransformation
import android.service.autofill.DateTransformation
import android.service.autofill.DateValueSanitizer
import android.service.autofill.LuhnChecksumValidator
import android.service.autofill.RegexValidator
import android.service.autofill.SaveInfo
import android.service.autofill.UserData
import android.util.SparseArray
import android.view.View
import android.view.autofill.AutofillManager
import android.view.autofill.VirtualViewFillInfo
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.regex.Pattern

/**
 * Diagnostics and control wrapper around the Android [AutofillManager] (API 26+).
 */
@RequiresApi(Build.VERSION_CODES.O)
class AutofillDiagnosticsHelper(
    context: Context
) {
    private val appContext: Context = context.applicationContext
    private val autofillManager: AutofillManager? =
        appContext.getSystemService(AutofillManager::class.java)

    private val _status = MutableStateFlow(inspectStatus())
    /** Current [AutofillStatusReport] snapshot. */
    val status: StateFlow<AutofillStatusReport> = _status.asStateFlow()

    private val _callbackEvents = MutableStateFlow<List<String>>(emptyList())
    /** Live log of [AutofillManager.AutofillCallback] events. */
    val callbackEvents: StateFlow<List<String>> = _callbackEvents.asStateFlow()

    private var isCallbackRegistered = false

    private val autofillCallback = object : AutofillManager.AutofillCallback() {
        override fun onAutofillEvent(view: View, event: Int) {
            val label = when (event) {
                EVENT_INPUT_SHOWN -> "EVENT_INPUT_SHOWN"
                EVENT_INPUT_HIDDEN -> "EVENT_INPUT_HIDDEN"
                EVENT_INPUT_UNAVAILABLE -> "EVENT_INPUT_UNAVAILABLE"
                else -> "EVENT($event)"
            }
            appendEvent("$label on view#${view.id}")
        }

        override fun onAutofillEvent(view: View, virtualId: Int, event: Int) {
            appendEvent("EVENT($event) on view#${view.id}/virtual#$virtualId")
        }
    }

    /**
     * Reads the current Autofill capability, field classification, and service state without mutating [status].
     */
    fun inspectStatus(): AutofillStatusReport {
        val manager = autofillManager
            ?: return AutofillStatusReport(
                isSupported = false,
                isEnabled = false,
                serviceComponentName = null,
                hasEnabledAutofillServices = false,
            )

        val serviceName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.autofillServiceComponentName?.flattenToShortString()
        } else {
            null
        }
        val classificationEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { manager.isFieldClassificationEnabled }.getOrDefault(false)
        } else {
            false
        }
        val defaultAlgo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { manager.defaultFieldClassificationAlgorithm }.getOrNull()
        } else {
            null
        }
        val availableAlgos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { manager.availableFieldClassificationAlgorithms }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val userDataId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { manager.userDataId ?: manager.userData?.id }.getOrNull()
        } else {
            null
        }
        val nextId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { manager.nextAutofillId.toString() }.getOrNull()
        } else {
            null
        }

        return AutofillStatusReport(
            isSupported = manager.isAutofillSupported,
            isEnabled = manager.isEnabled,
            serviceComponentName = serviceName,
            hasEnabledAutofillServices = manager.hasEnabledAutofillServices(),
            isFieldClassificationEnabled = classificationEnabled,
            defaultClassificationAlgorithm = defaultAlgo,
            availableClassificationAlgorithms = availableAlgos,
            userDataId = userDataId,
            nextAutofillId = nextId,
        )
    }

    /**
     * Re-evaluates the Autofill state and emits the updated [AutofillStatusReport] to [status].
     */
    fun refreshStatus(): AutofillStatusReport {
        val report = inspectStatus()
        _status.value = report
        return report
    }

    /**
     * Registers [AutofillManager.AutofillCallback] to receive live input shown/hidden events.
     */
    fun registerCallback(): Boolean {
        val manager = autofillManager ?: return false
        if (!isCallbackRegistered) {
            manager.registerCallback(autofillCallback)
            isCallbackRegistered = true
            appendEvent("registerCallback() attached")
        }
        return true
    }

    /**
     * Unregisters [AutofillManager.AutofillCallback].
     */
    fun unregisterCallback(): Boolean {
        val manager = autofillManager ?: return false
        if (isCallbackRegistered) {
            manager.unregisterCallback(autofillCallback)
            isCallbackRegistered = false
            appendEvent("unregisterCallback() detached")
        }
        return true
    }

    /**
     * Clears the recorded [callbackEvents] log.
     */
    fun clearEvents() {
        _callbackEvents.value = emptyList()
    }

    /**
     * Requests the system to show autofill suggestions for [view].
     * Returns `true` if [AutofillManager] is available and enabled.
     */
    fun requestAutofill(view: View): Boolean {
        val manager = autofillManager ?: return false
        if (!manager.isAutofillSupported || !manager.isEnabled) return false
        manager.requestAutofill(view)
        appendEvent("requestAutofill() dispatched")
        return true
    }

    /**
     * Requests the system to show the Autofill Fill Dialog for [view] (API 33+).
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun showAutofillDialog(view: View): Boolean {
        val manager = autofillManager ?: return false
        val shown = runCatching { manager.showAutofillDialog(view) }.getOrDefault(false)
        appendEvent("showAutofillDialog() -> $shown")
        return shown
    }

    /**
     * Notifies [AutofillManager] of view enter, value change, click, exit, visibility, and virtual views.
     */
    fun notifyViewLifecycleSample(view: View, isVisible: Boolean): Boolean {
        val manager = autofillManager ?: return false
        manager.notifyViewEntered(view)
        manager.notifyViewClicked(view)
        manager.notifyValueChanged(view)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            manager.notifyViewVisibilityChanged(view, isVisible)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val virtuals = SparseArray<VirtualViewFillInfo>()
            manager.notifyVirtualViewsReady(view, virtuals)
        }
        manager.notifyViewExited(view)
        appendEvent("notifyViewEntered/Clicked/ValueChanged/Visibility/Exited dispatched")
        return true
    }

    /**
     * Configures sample [UserData] for field classification (API 28+).
     */
    @RequiresApi(Build.VERSION_CODES.P)
    fun configureSampleUserData(
        userDataId: String,
        sampleValue: String,
        categoryId: String = "email",
    ): Boolean {
        val manager = autofillManager ?: return false
        val algo = manager.defaultFieldClassificationAlgorithm
        val builder = UserData.Builder(userDataId, sampleValue, categoryId)
        if (algo != null) {
            builder.setFieldClassificationAlgorithm(algo, null)
        }
        return runCatching {
            manager.userData = builder.build()
            refreshStatus()
            appendEvent("setUserData(id=$userDataId) applied")
            true
        }.getOrDefault(false)
    }

    /**
     * Disables autofill services for the current user via [AutofillManager.disableAutofillServices].
     */
    fun disableAutofillServices(): Boolean {
        val manager = autofillManager ?: return false
        return runCatching {
            manager.disableAutofillServices()
            refreshStatus()
            appendEvent("disableAutofillServices() invoked")
            true
        }.getOrDefault(false)
    }

    /**
     * Commits the current autofill session context so the provider can offer to save credentials.
     * Returns `true` if [AutofillManager] is available.
     */
    fun commit(): Boolean {
        val manager = autofillManager ?: return false
        manager.commit()
        appendEvent("commit() invoked")
        return true
    }

    /**
     * Cancels the current autofill session without saving.
     * Returns `true` if [AutofillManager] is available.
     */
    fun cancel(): Boolean {
        val manager = autofillManager ?: return false
        manager.cancel()
        appendEvent("cancel() invoked")
        return true
    }

    /**
     * Returns the list of [AutofillManager] intent extra keys supported on this OS level.
     */
    fun supportedIntentExtras(): List<String> = buildList {
        add(AutofillManager.EXTRA_ASSIST_STRUCTURE)
        add(AutofillManager.EXTRA_AUTHENTICATION_RESULT)
        add(AutofillManager.EXTRA_CLIENT_STATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            add(AutofillManager.EXTRA_INLINE_SUGGESTIONS_REQUEST)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(AutofillManager.EXTRA_AUTHENTICATION_RESULT_EPHEMERAL_DATASET)
        }
    }

    /**
     * Builds sample [DateTransformation], [CharSequenceTransformation], [BatchUpdates], and
     * [FieldClassification] instances for [view] to verify Autofill presentation & classification APIs.
     */
    fun buildTransformationAndClassificationDiagnostics(view: View?): AutofillTransformationDiagnostics {
        val autofillId = view?.autofillId
            ?: return AutofillTransformationDiagnostics(
                dateTransformationSummary = "No AutofillId (target view not attached)",
                charSequenceTransformationSummary = "No AutofillId (target view not attached)",
                batchUpdatesSummary = "No AutofillId (target view not attached)",
                fieldClassificationSummary = "No AutofillId (target view not attached)",
            )

        val dateSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            runCatching {
                DateTransformation(autofillId, DateFormat.getDateInstance()).toString()
            }.getOrElse { "Error: ${it.message}" }
        } else {
            "Requires API 27+"
        }

        var charSeqTransform: CharSequenceTransformation? = null
        val charSeqSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            runCatching {
                val built = CharSequenceTransformation.Builder(
                    autofillId,
                    Pattern.compile("^(.*)$"),
                    "Masked: $1",
                ).addField(autofillId, Pattern.compile(".*"), "...").build()
                charSeqTransform = built
                built.toString()
            }.getOrElse { "Error: ${it.message}" }
        } else {
            "Requires API 27+"
        }

        val batchSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val builder = BatchUpdates.Builder()
                    .updateTemplate(RemoteViews(appContext.packageName, android.R.layout.simple_list_item_1))
                charSeqTransform?.let { builder.transformChild(android.R.id.text1, it) }
                builder.build().toString()
            }.getOrElse { "Error: ${it.message}" }
        } else {
            "Requires API 28+"
        }

        val classificationSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                val fc = FieldClassification(
                    autofillId,
                    setOf(View.AUTOFILL_HINT_USERNAME, View.AUTOFILL_HINT_EMAIL_ADDRESS),
                )
                "id=${fc.autofillId}, hints=${fc.hints.joinToString()}"
            }.getOrElse { "Error: ${it.message}" }
        } else {
            "Requires API 34+"
        }

        appendEvent("Built DateTransformation, CharSequenceTransformation, BatchUpdates & FieldClassification diagnostics")
        return AutofillTransformationDiagnostics(
            dateTransformationSummary = dateSummary,
            charSequenceTransformationSummary = charSeqSummary,
            batchUpdatesSummary = batchSummary,
            fieldClassificationSummary = classificationSummary,
        )
    }

    /**
     * Constructs [LuhnChecksumValidator], [RegexValidator] (API 27+), [DateValueSanitizer] (API 28+),
     * and wires them into [SaveInfo.Builder.setValidator] / [SaveInfo.Builder.addSanitizer] for [view].
     */
    fun inspectAutofillValidatorsAndSanitizers(view: View?): AutofillValidatorsSnapshot {
        val validatorsSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1
        val sanitizersSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        val autofillId = view?.autofillId
            ?: return AutofillValidatorsSnapshot(
                isValidatorsSupported = validatorsSupported,
                isSanitizersSupported = sanitizersSupported,
                luhnValidatorSummary = "No AutofillId (target view not attached)",
                regexValidatorSummary = "No AutofillId (target view not attached)",
                dateSanitizerSummary = "No AutofillId (target view not attached)",
                saveInfoSummary = "No AutofillId (target view not attached)",
            )

        var luhnValidator: LuhnChecksumValidator? = null
        val luhnSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            runCatching {
                LuhnChecksumValidator(autofillId).also { luhnValidator = it }.toString()
            }.getOrElse { "Error: ${it.message}" }
        } else {
            "Requires API 27+"
        }

        val regexSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            runCatching {
                RegexValidator(autofillId, Pattern.compile("^\\d{4,6}$")).toString()
            }.getOrElse { "Error: ${it.message}" }
        } else {
            "Requires API 27+"
        }

        var dateSanitizer: DateValueSanitizer? = null
        val dateSanitizerSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                DateValueSanitizer(DateFormat.getDateInstance()).also { dateSanitizer = it }.toString()
            }.getOrElse { "Error: ${it.message}" }
        } else {
            "Requires API 28+"
        }

        val saveInfoSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            runCatching {
                val builder = SaveInfo.Builder(
                    SaveInfo.SAVE_DATA_TYPE_CREDIT_CARD,
                    arrayOf(autofillId),
                )
                luhnValidator?.let { builder.setValidator(it) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    dateSanitizer?.let { builder.addSanitizer(it, autofillId) }
                }
                builder.build().toString()
            }.getOrElse { "Error: ${it.message}" }
        } else {
            "Requires API 27+"
        }

        appendEvent("Inspected LuhnChecksumValidator, RegexValidator, DateValueSanitizer & SaveInfo.Builder")
        return AutofillValidatorsSnapshot(
            isValidatorsSupported = validatorsSupported,
            isSanitizersSupported = sanitizersSupported,
            luhnValidatorSummary = luhnSummary,
            regexValidatorSummary = regexSummary,
            dateSanitizerSummary = dateSanitizerSummary,
            saveInfoSummary = saveInfoSummary,
        )
    }

    private fun appendEvent(msg: String) {
        _callbackEvents.value = (_callbackEvents.value + msg).takeLast(50)
    }

    companion object {
        /**
         * Returns `true` if the device OS version supports [AutofillManager] (API 26+).
         */
        fun isApiSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
    }
}
