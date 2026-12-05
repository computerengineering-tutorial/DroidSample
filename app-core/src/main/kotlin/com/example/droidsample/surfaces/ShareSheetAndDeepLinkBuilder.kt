package com.example.droidsample.surfaces

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Parcelable
import android.provider.Settings
import android.service.chooser.ChooserAction
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi

/**
 * Specification for a custom action in the Android 14+ (API 34+) system ShareSheet.
 */
data class ShareCustomActionSpec(
    val label: String,
    @param:DrawableRes val iconResId: Int,
    val pendingIntent: PendingIntent,
)

/**
 * Builds system ShareSheet chooser intents with Android 14+ [ChooserAction]s and
 * inspects App Links domain verification state via [DomainVerificationManager] (API 31+).
 */
object ShareSheetAndDeepLinkBuilder {

    /**
     * Builds a system share chooser [Intent] with optional [initialIntents] (`EXTRA_INITIAL_INTENTS`)
     * and Android 14+ custom actions (`EXTRA_CHOOSER_CUSTOM_ACTIONS`).
     */
    fun buildShareSheetIntent(
        context: Context,
        text: String,
        subject: String? = null,
        chooserTitle: String = "Share via DroidSample",
        customActions: List<ShareCustomActionSpec> = emptyList(),
        initialIntents: List<Intent> = emptyList(),
    ): Intent {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            if (!subject.isNullOrBlank()) {
                putExtra(Intent.EXTRA_SUBJECT, subject)
            }
        }

        val chooserIntent = Intent.createChooser(sendIntent, chooserTitle)

        if (initialIntents.isNotEmpty()) {
            chooserIntent.putExtra(
                Intent.EXTRA_INITIAL_INTENTS,
                initialIntents.toTypedArray<Parcelable>(),
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && customActions.isNotEmpty()) {
            attachChooserCustomActions(context, chooserIntent, customActions)
        }

        return chooserIntent
    }

    /**
     * Convenience helper creating a [ShareCustomActionSpec] that opens an in-app deep link.
     */
    fun createDeepLinkCustomAction(
        context: Context,
        label: String,
        targetRoute: String,
        @DrawableRes iconResId: Int = android.R.drawable.ic_menu_share,
        requestCode: Int = targetRoute.hashCode(),
    ): ShareCustomActionSpec {
        val intent = AppShortcutsManager.buildDeepLinkIntent(context, targetRoute)
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return ShareCustomActionSpec(
            label = label,
            iconResId = iconResId,
            pendingIntent = pendingIntent,
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun attachChooserCustomActions(
        context: Context,
        chooserIntent: Intent,
        customActions: List<ShareCustomActionSpec>,
    ) {
        val actions = customActions.map { spec ->
            ChooserAction.Builder(
                Icon.createWithResource(context, spec.iconResId),
                spec.label,
                spec.pendingIntent,
            ).build()
        }.toTypedArray()
        chooserIntent.putExtra(Intent.EXTRA_CHOOSER_CUSTOM_ACTIONS, actions)
    }

    /**
     * Inspects [DomainVerificationManager] (Android 12+ / API 31+) for the host app's
     * App Links verification state.
     */
    fun inspectDomainVerification(context: Context): DomainVerificationReport {
        val packageName = context.packageName
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return DomainVerificationReport(
                isSupported = false,
                packageName = packageName,
                isLinkHandlingAllowed = false,
                domains = emptyList(),
                errorMessage = "DomainVerificationManager requires Android 12 (API 31+).",
            )
        }
        return inspectDomainVerificationApi31(context, packageName)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun inspectDomainVerificationApi31(
        context: Context,
        packageName: String,
    ): DomainVerificationReport {
        val manager = context.getSystemService(DomainVerificationManager::class.java)
            ?: return DomainVerificationReport(
                isSupported = false,
                packageName = packageName,
                isLinkHandlingAllowed = false,
                domains = emptyList(),
                errorMessage = "DomainVerificationManager system service unavailable.",
            )

        return try {
            val userState = manager.getDomainVerificationUserState(packageName)
            if (userState == null) {
                DomainVerificationReport(
                    isSupported = true,
                    packageName = packageName,
                    isLinkHandlingAllowed = false,
                    domains = emptyList(),
                    errorMessage = "No domain verification state returned for $packageName.",
                )
            } else {
                val entries = userState.hostToStateMap
                    .entries
                    .sortedBy { it.key }
                    .map { (domain, stateCode) ->
                        val state = when (stateCode) {
                            DomainVerificationUserState.DOMAIN_STATE_VERIFIED -> DomainLinkState.VERIFIED
                            DomainVerificationUserState.DOMAIN_STATE_SELECTED -> DomainLinkState.SELECTED
                            else -> DomainLinkState.NONE
                        }
                        DomainVerificationEntry(domain = domain, state = state)
                    }

                DomainVerificationReport(
                    isSupported = true,
                    packageName = packageName,
                    isLinkHandlingAllowed = userState.isLinkHandlingAllowed,
                    domains = entries,
                )
            }
        } catch (e: PackageManager.NameNotFoundException) {
            DomainVerificationReport(
                isSupported = true,
                packageName = packageName,
                isLinkHandlingAllowed = false,
                domains = emptyList(),
                errorMessage = e.message ?: "Package not found: $packageName",
            )
        }
    }

    /**
     * Builds an [Intent] opening the system "Open by default" settings page for App Links (API 31+),
     * falling back to App Details settings on older API levels.
     */
    fun buildAppLinksSettingsIntent(context: Context): Intent {
        val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS
        } else {
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS
        }
        return Intent(action, Uri.fromParts("package", context.packageName, null)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
