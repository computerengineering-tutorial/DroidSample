package com.example.droidsample.identity

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.credentials.ClearCredentialStateException
import android.credentials.CreateCredentialException
import android.credentials.GetCredentialException
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.os.OutcomeReceiver
import android.service.credentials.Action
import android.service.credentials.BeginCreateCredentialRequest
import android.service.credentials.BeginCreateCredentialResponse
import android.service.credentials.BeginGetCredentialOption
import android.service.credentials.BeginGetCredentialRequest
import android.service.credentials.BeginGetCredentialResponse
import android.service.credentials.CallingAppInfo
import android.service.credentials.ClearCredentialStateRequest
import android.service.credentials.CreateEntry
import android.service.credentials.CredentialEntry
import android.service.credentials.CredentialProviderService
import androidx.annotation.RequiresApi

/**
 * Sample [CredentialProviderService] (API 34+) demonstrating how a credential provider
 * handles begin-create, begin-get, and clear-state requests from Android's Credential Manager.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class AppCredentialProviderService : CredentialProviderService() {

    /**
     * Handles passkey/password creation pre-flight requests and returns a [CreateEntry] slice.
     */
    override fun onBeginCreateCredential(
        request: BeginCreateCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginCreateCredentialResponse, CreateCredentialException>,
    ) {
        if (cancellationSignal.isCanceled) return

        val callingInfo: CallingAppInfo? = request.callingAppInfo
        val callingLabel = callingInfo?.origin ?: callingInfo?.packageName ?: packageName
        val requestType = request.type
        val dataSize = request.data.size()

        val slice = buildProviderSlice(
            title = "Save to DroidSample",
            subtitle = "$requestType for $callingLabel ($dataSize keys)",
            actionId = "create_${requestType.hashCode()}",
        )
        val response = BeginCreateCredentialResponse.Builder()
            .addCreateEntry(CreateEntry(slice))
            .build()
        callback.onResult(response)
    }

    /**
     * Handles credential retrieval pre-flight requests and populates [CredentialEntry] and [Action] items.
     */
    override fun onBeginGetCredential(
        request: BeginGetCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginGetCredentialResponse, GetCredentialException>,
    ) {
        if (cancellationSignal.isCanceled) return

        val callingInfo: CallingAppInfo? = request.callingAppInfo
        val callingLabel = callingInfo?.origin ?: callingInfo?.packageName ?: packageName
        val options: List<BeginGetCredentialOption> = request.beginGetCredentialOptions

        val builder = BeginGetCredentialResponse.Builder()
        options.forEach { option ->
            val entrySlice = buildProviderSlice(
                title = "DroidSample Credential (${option.id})",
                subtitle = "${option.type} • $callingLabel",
                actionId = "get_${option.id}",
            )
            builder.addCredentialEntry(CredentialEntry(option, entrySlice))
        }

        val manageSlice = buildProviderSlice(
            title = "Manage DroidSample Vault",
            subtitle = "${options.size} option(s) • ${callingInfo?.signingInfo != null}",
            actionId = "manage_vault",
        )
        builder.addAction(Action(manageSlice))
        callback.onResult(builder.build())
    }

    /**
     * Handles requests to clear cached credential selection state for a calling app.
     */
    override fun onClearCredentialState(
        request: ClearCredentialStateRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<Void, ClearCredentialStateException>,
    ) {
        if (cancellationSignal.isCanceled) return
        val callingInfo = request.callingAppInfo.packageName to request.data.size()
        check(callingInfo.second >= 0)
        callback.onResult(null)
    }

    @Suppress("DEPRECATION")
    private fun buildProviderSlice(
        title: String,
        subtitle: String,
        actionId: String,
    ): android.app.slice.Slice {
        val pendingIntent = PendingIntent.getActivity(
            this,
            actionId.hashCode(),
            Intent().setPackage(packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val icon = Icon.createWithResource(this, android.R.drawable.ic_lock_idle_lock)
        return android.app.slice.Slice.Builder(
            Uri.parse("content://$packageName/credential/$actionId"),
            null,
        )
            .addText(title, null, listOf("title"))
            .addText(subtitle, null, listOf("subtitle"))
            .addIcon(icon, null, listOf("icon"))
            .addAction(
                pendingIntent,
                android.app.slice.Slice.Builder(
                    Uri.parse("content://$packageName/act/$actionId"),
                    null,
                ).build(),
                null,
            )
            .build()
    }

    companion object {
        /**
         * Returns the [ComponentName] for [AppCredentialProviderService].
         */
        fun componentName(context: Context): ComponentName =
            ComponentName(context.applicationContext, AppCredentialProviderService::class.java)

        /**
         * Returns metadata key-value pairs describing [AppCredentialProviderService] and its SDK constants.
         */
        fun describeCapabilities(context: Context): List<Pair<String, String>> = listOf(
            "Component" to componentName(context).flattenToShortString(),
            "Service Interface" to SERVICE_INTERFACE,
            "Meta-Data Key" to SERVICE_META_DATA,
            "Supported API" to "Android 14+ (API 34+)",
        )
    }
}
