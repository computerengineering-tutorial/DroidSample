package com.example.droidsample.identity

import android.accounts.Account
import android.accounts.AccountManager
import android.accounts.AuthenticatorDescription
import android.accounts.OnAccountsUpdateListener
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Build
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
