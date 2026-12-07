package com.example.droidsample.identity

import android.accounts.Account
import android.accounts.AccountManager
import android.accounts.AccountManagerCallback
import android.accounts.AuthenticatorDescription
import android.accounts.OnAccountsUpdateListener
import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.BlockedNumberContract
import android.window.SplashScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Inspects registered device accounts and authenticators via [AccountManager] (API 24+).
 */
class AccountDirectoryLab(
    context: Context,
) {
    private val appContext: Context = context.applicationContext
    private val accountManager: AccountManager = AccountManager.get(appContext)

    private var isObserving = false

    private val _snapshot = MutableStateFlow(readSnapshot())
    /** Current [AccountDirectorySnapshot] of visible accounts and authenticators. */
    val snapshot: StateFlow<AccountDirectorySnapshot> = _snapshot.asStateFlow()

    private val accountsListener = OnAccountsUpdateListener { _ ->
        _snapshot.value = readSnapshot()
    }

    /**
     * Reads all visible [Account]s and [AuthenticatorDescription]s without mutating [snapshot].
     */
    @SuppressLint("MissingPermission")
    fun readSnapshot(): AccountDirectorySnapshot {
        val rawAccounts = runCatching { accountManager.accounts }.getOrDefault(emptyArray())
        val rawAuthenticators = runCatching { accountManager.authenticatorTypes }.getOrDefault(emptyArray())

        val accountEntries = rawAccounts.map { mapAccount(it) }
        val authEntries = rawAuthenticators.map { mapAuthenticator(it) }

        return AccountDirectorySnapshot(
            accounts = accountEntries,
            authenticators = authEntries,
            isObserving = isObserving,
            lastUpdatedMs = System.currentTimeMillis(),
        )
    }

    /**
     * Refreshes [snapshot] from [AccountManager] and returns the updated snapshot.
     */
    fun refresh(): AccountDirectorySnapshot {
        val updated = readSnapshot()
        _snapshot.value = updated
        return updated
    }

    /**
     * Queries accounts matching [accountType] via [AccountManager.getAccountsByType]
     * or [AccountManager.getAccountsByTypeForPackage] (API 26+) when [packageName] is provided.
     */
    @SuppressLint("MissingPermission")
    fun queryAccountsByType(accountType: String, packageName: String? = null): List<AccountEntry> {
        val accounts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageName.isNullOrBlank()) {
            runCatching { accountManager.getAccountsByTypeForPackage(accountType, packageName) }
                .getOrDefault(emptyArray())
        } else {
            runCatching { accountManager.getAccountsByType(accountType) }
                .getOrDefault(emptyArray())
        }
        return accounts.map { mapAccount(it) }
    }

    /**
     * Probes [AccountManager.getAccountsAndVisibilityForPackage] (API 26+) for [packageName] and [accountType].
     */
    @SuppressLint("MissingPermission")
    fun probeAccountsAndVisibilityForPackage(
        packageName: String,
        accountType: String,
    ): AccountProbeReport {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return AccountProbeReport(
                operation = "getAccountsAndVisibilityForPackage",
                succeeded = false,
                summary = "Requires API 26+ (current=${Build.VERSION.SDK_INT})",
                details = "AccountManager.getAccountsAndVisibilityForPackage is unavailable below API 26.",
            )
        }
        return runCatching {
            val map = accountManager.getAccountsAndVisibilityForPackage(
                packageName.ifBlank { appContext.packageName },
                accountType.ifBlank { null },
            )
            val lines = map.entries.joinToString("\n") { (acct, vis) ->
                "${acct.name} (${acct.type}) -> ${visibilityLabel(vis)}"
            }.ifBlank { "No visible accounts returned for package '$packageName'." }
            AccountProbeReport(
                operation = "getAccountsAndVisibilityForPackage",
                succeeded = true,
                summary = "${map.size} account(s) mapped for $packageName",
                details = lines,
            )
        }.getOrElse { err ->
            AccountProbeReport(
                operation = "getAccountsAndVisibilityForPackage",
                succeeded = false,
                summary = "Failed: ${err.javaClass.simpleName}",
                details = err.message ?: err.toString(),
            )
        }
    }

    /**
     * Queries accounts matching [accountType] and optional [features] asynchronously via
     * [AccountManager.getAccountsByTypeAndFeatures], delivering an [AccountProbeReport] to [onResult].
     */
    @SuppressLint("MissingPermission")
    fun probeAccountsByTypeAndFeatures(
        accountType: String,
        features: Array<String>?,
        onResult: (AccountProbeReport) -> Unit,
    ) {
        val handler = Handler(Looper.getMainLooper())
        val callback = AccountManagerCallback<Array<Account>> { future ->
            val report = runCatching {
                val accounts = future.result ?: emptyArray()
                val lines = accounts.joinToString("\n") { "${it.name} (${it.type})" }
                    .ifBlank { "No accounts matched type='$accountType', features=${features?.joinToString() ?: "none"}." }
                AccountProbeReport(
                    operation = "getAccountsByTypeAndFeatures",
                    succeeded = true,
                    summary = "${accounts.size} account(s) matched",
                    details = lines,
                )
            }.getOrElse { err ->
                AccountProbeReport(
                    operation = "getAccountsByTypeAndFeatures",
                    succeeded = false,
                    summary = "Future failed: ${err.javaClass.simpleName}",
                    details = err.message ?: err.toString(),
                )
            }
            onResult(report)
        }
        runCatching {
            accountManager.getAccountsByTypeAndFeatures(accountType, features, callback, handler)
        }.onFailure { err ->
            onResult(
                AccountProbeReport(
                    operation = "getAccountsByTypeAndFeatures",
                    succeeded = false,
                    summary = "Dispatch failed: ${err.javaClass.simpleName}",
                    details = err.message ?: err.toString(),
                ),
            )
        }
    }

    /**
     * Attempts [AccountManager.addAccountExplicitly] for [accountName] and [accountType].
     * Typically requires the caller to own the authenticator for [accountType].
     */
    @SuppressLint("MissingPermission")
    fun probeAddAccountExplicitly(
        accountName: String,
        accountType: String,
    ): AccountProbeReport {
        val safeName = accountName.ifBlank { "demo@droidsample.dev" }
        val safeType = accountType.ifBlank { "com.example.droidsample.account" }
        val account = Account(safeName, safeType)
        val userData = Bundle().apply { putString("origin", "droidsample_lab") }
        return runCatching {
            val added = accountManager.addAccountExplicitly(account, null, userData)
            AccountProbeReport(
                operation = "addAccountExplicitly",
                succeeded = added,
                summary = if (added) "Account added: $safeName" else "Returned false (authenticator ownership required)",
                details = "Account($safeName, $safeType) -> added=$added",
            )
        }.getOrElse { err ->
            AccountProbeReport(
                operation = "addAccountExplicitly",
                succeeded = false,
                summary = "Blocked: ${err.javaClass.simpleName}",
                details = err.message ?: err.toString(),
            )
        }
    }

    /**
     * Dispatches [AccountManager.confirmCredentials] for [accountName] and [accountType],
     * reporting the outcome to [onResult].
     */
    @SuppressLint("MissingPermission")
    fun probeConfirmCredentials(
        accountName: String,
        accountType: String,
        activity: Activity?,
        onResult: (AccountProbeReport) -> Unit,
    ) {
        val safeName = accountName.ifBlank { "demo@droidsample.dev" }
        val safeType = accountType.ifBlank { "com.google" }
        val account = Account(safeName, safeType)
        val handler = Handler(Looper.getMainLooper())
        val callback = AccountManagerCallback<Bundle> { future ->
            val report = runCatching {
                val bundle = future.result
                val keys = bundle?.keySet()?.joinToString(", ").orEmpty().ifBlank { "none" }
                AccountProbeReport(
                    operation = "confirmCredentials",
                    succeeded = true,
                    summary = "Completed (keys=$keys)",
                    details = "Account=$safeName ($safeType), bundleKeys=[$keys]",
                )
            }.getOrElse { err ->
                AccountProbeReport(
                    operation = "confirmCredentials",
                    succeeded = false,
                    summary = "Failed: ${err.javaClass.simpleName}",
                    details = err.message ?: err.toString(),
                )
            }
            onResult(report)
        }
        runCatching {
            accountManager.confirmCredentials(account, Bundle(), activity, callback, handler)
        }.onFailure { err ->
            onResult(
                AccountProbeReport(
                    operation = "confirmCredentials",
                    succeeded = false,
                    summary = "Dispatch failed: ${err.javaClass.simpleName}",
                    details = err.message ?: err.toString(),
                ),
            )
        }
    }

    /**
     * Registers [OnAccountsUpdateListener] to observe account directory changes.
     */
    fun startObserving() {
        if (!isObserving) {
            runCatching {
                accountManager.addOnAccountsUpdatedListener(accountsListener, null, true)
                isObserving = true
            }
        }
        _snapshot.value = readSnapshot()
    }

    /**
     * Unregisters [OnAccountsUpdateListener].
     */
    fun stopObserving() {
        if (isObserving) {
            runCatching { accountManager.removeOnAccountsUpdatedListener(accountsListener) }
            isObserving = false
        }
        _snapshot.value = readSnapshot()
    }

    /**
     * Builds a system account-chooser [Intent] via [AccountManager.newChooseAccountIntent].
     */
    fun buildChooseAccountIntent(allowableTypes: Array<String>? = null): Intent =
        AccountManager.newChooseAccountIntent(
            null,
            null,
            allowableTypes,
            "Select an account for DroidSample",
            null,
            null,
            null,
        )

    /**
     * Inspects [ActivityOptions] (`makeBasic`, `setLaunchBounds`, `setLockTaskEnabled`,
     * `setSplashScreenStyle`, `toBundle`) and [BlockedNumberContract] (`canCurrentUserBlockNumbers`,
     * `isBlocked`) for [phoneNumber].
     */
    fun inspectActivityOptionsAndBlockedNumbers(phoneNumber: String): ActivityOptionsAndBlockedReport {
        val options = ActivityOptions.makeBasic().apply {
            setLaunchBounds(Rect(0, 0, 800, 1200))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                setLockTaskEnabled(false)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                setSplashScreenStyle(SplashScreen.SPLASH_SCREEN_STYLE_ICON)
            }
        }
        val bundle = options.toBundle()
        val keyCount = bundle?.keySet()?.size ?: 0
        val optionsSummary = buildString {
            append("bounds=(0,0,800,1200)")
            append(", lockTask=")
            append(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) "supported(28+)" else "API 28+")
            append(", splashStyle=")
            append(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "ICON(33+)" else "API 33+")
            append(", bundleKeys=$keyCount")
        }

        val canBlock = runCatching {
            BlockedNumberContract.canCurrentUserBlockNumbers(appContext)
        }.getOrDefault(false)

        val blockedStatus = try {
            if (BlockedNumberContract.isBlocked(appContext, phoneNumber)) {
                "Blocked"
            } else {
                "Not blocked"
            }
        } catch (se: SecurityException) {
            "SecurityException (requires default dialer/carrier): ${se.message}"
        } catch (t: Throwable) {
            "${t.javaClass.simpleName}: ${t.message}"
        }

        return ActivityOptionsAndBlockedReport(
            activityOptionsSummary = optionsSummary,
            activityOptionsBundleKeysCount = keyCount,
            canCurrentUserBlockNumbers = canBlock,
            checkedNumber = phoneNumber,
            isNumberBlockedStatus = blockedStatus,
        )
    }

    /**
     * Formats an [AccountManager] visibility constant into a human-readable label.
     */
    fun visibilityLabel(visibility: Int): String = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        when (visibility) {
            AccountManager.VISIBILITY_VISIBLE -> "VISIBLE"
            AccountManager.VISIBILITY_USER_MANAGED_VISIBLE -> "USER_MANAGED_VISIBLE"
            AccountManager.VISIBILITY_NOT_VISIBLE -> "NOT_VISIBLE"
            AccountManager.VISIBILITY_USER_MANAGED_NOT_VISIBLE -> "USER_MANAGED_NOT_VISIBLE"
            AccountManager.VISIBILITY_UNDEFINED -> "UNDEFINED"
            else -> "CODE($visibility)"
        }
    } else {
        "API < 26"
    }

    @SuppressLint("MissingPermission")
    private fun mapAccount(account: Account): AccountEntry {
        val visibility = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { accountManager.getAccountVisibility(account, appContext.packageName) }
                .getOrDefault(AccountManager.VISIBILITY_UNDEFINED)
        } else {
            AccountManager.VISIBILITY_UNDEFINED
        }
        val hasToken = runCatching { accountManager.peekAuthToken(account, "oauth2") != null }
            .getOrDefault(false)
        return AccountEntry(
            name = account.name,
            type = account.type,
            visibility = visibility,
            hasAuthToken = hasToken,
        )
    }

    private fun mapAuthenticator(desc: AuthenticatorDescription): AuthenticatorEntry =
        AuthenticatorEntry(
            type = desc.type,
            packageName = desc.packageName,
            labelId = desc.labelId,
            iconId = desc.iconId,
            customTokens = desc.customTokens,
        )
}
