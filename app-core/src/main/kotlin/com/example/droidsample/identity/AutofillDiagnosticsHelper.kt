package com.example.droidsample.identity

import android.content.Context
import android.os.Build
import android.view.View
import android.view.autofill.AutofillManager
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Diagnostics and control wrapper around the Android [AutofillManager] (API 26+).
 */
@RequiresApi(Build.VERSION_CODES.O)
class AutofillDiagnosticsHelper(
    context: Context
) {
    private val autofillManager: AutofillManager? =
        context.applicationContext.getSystemService(AutofillManager::class.java)

    private val _status = MutableStateFlow(inspectStatus())
    val status: StateFlow<AutofillStatusReport> = _status.asStateFlow()

    /**
     * Reads the current Autofill capability and service state without mutating [status].
     */
    fun inspectStatus(): AutofillStatusReport {
        val manager = autofillManager
            ?: return AutofillStatusReport(
                isSupported = false,
                isEnabled = false,
                serviceComponentName = null,
                hasEnabledAutofillServices = false
            )

        val serviceName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.autofillServiceComponentName?.flattenToShortString()
        } else {
            null
        }

        return AutofillStatusReport(
            isSupported = manager.isAutofillSupported,
            isEnabled = manager.isEnabled,
            serviceComponentName = serviceName,
            hasEnabledAutofillServices = manager.hasEnabledAutofillServices()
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
     * Requests the system to show autofill suggestions for [view].
     * Returns `true` if [AutofillManager] is available and enabled.
     */
    fun requestAutofill(view: View): Boolean {
        val manager = autofillManager ?: return false
        if (!manager.isAutofillSupported || !manager.isEnabled) return false
        manager.requestAutofill(view)
        return true
    }

    /**
     * Commits the current autofill session context so the provider can offer to save credentials.
     * Returns `true` if [AutofillManager] is available.
     */
    fun commit(): Boolean {
        val manager = autofillManager ?: return false
        manager.commit()
        return true
    }

    /**
     * Cancels the current autofill session without saving.
     * Returns `true` if [AutofillManager] is available.
     */
    fun cancel(): Boolean {
        val manager = autofillManager ?: return false
        manager.cancel()
        return true
    }

    companion object {
        /**
         * Returns `true` if the device OS version supports [AutofillManager] (API 26+).
         */
        fun isApiSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
    }
}
