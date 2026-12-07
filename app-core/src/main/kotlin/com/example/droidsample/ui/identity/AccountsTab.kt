package com.example.droidsample.ui.identity

import android.accounts.AccountManager
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.identity.AccountDirectoryLab
import com.example.droidsample.identity.AccountEntry
import com.example.droidsample.identity.AccountProbeReport
import com.example.droidsample.identity.ActivityOptionsAndBlockedReport
import com.example.droidsample.identity.AuthenticatorEntry
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/** Tab for inspecting registered device accounts and authenticators via [AccountManager]. */
@Composable
internal fun AccountsTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lab = remember(context) { AccountDirectoryLab(context) }
    val snapshot by lab.snapshot.collectAsStateWithLifecycle()

    var observeChanges by rememberSaveable { mutableStateOf(true) }
    var filterType by rememberSaveable { mutableStateOf("com.google") }
    var filterPackage by rememberSaveable { mutableStateOf(context.packageName) }
    var featuresInput by rememberSaveable { mutableStateOf("") }
    var probeAccountName by rememberSaveable { mutableStateOf("demo@droidsample.dev") }
    var blockedNumberInput by rememberSaveable { mutableStateOf("+15550199") }
    var filteredAccounts by remember { mutableStateOf<List<AccountEntry>?>(null) }
    var probeReport by remember { mutableStateOf<AccountProbeReport?>(null) }
    var optionsAndBlockedReport by remember { mutableStateOf<ActivityOptionsAndBlockedReport?>(null) }
    var feedback by remember { mutableStateOf<String?>(null) }

    val chooseAccountLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        feedback = if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val name = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
            val type = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_TYPE)
            "Selected account: $name ($type)"
        } else {
            "Account chooser dismissed (resultCode=${result.resultCode})"
        }
    }

    DisposableEffect(lab, observeChanges) {
        if (observeChanges) lab.startObserving() else lab.stopObserving()
        onDispose { lab.stopObserving() }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabBanner(
                title = "AccountManager Directory",
                message = "Inspect visible Account entries, AuthenticatorDescription providers, account visibility, and launch the system account picker.",
                tone = LabTone.INFO,
                icon = Icons.Default.AccountCircle,
            )
        }

        item {
            LabSectionCard(title = "Directory Summary") {
                LabMetricGrid(
                    metrics = listOf(
                        LabMetric("Visible Accounts", snapshot.accounts.size.toString()),
                        LabMetric("Authenticators", snapshot.authenticators.size.toString()),
                    ),
                )
                LabBooleanRow("OnAccountsUpdateListener", snapshot.isObserving, trueLabel = "Observing", falseLabel = "Paused")
                LabKeyValueRow(
                    label = "Last Updated",
                    value = snapshot.lastUpdatedMs?.let { LabFormatters.formatTimestamp(it) } ?: "N/A",
                    monospace = true,
                )
                LabSwitchRow(
                    title = "Observe Account Changes",
                    checked = observeChanges,
                    onCheckedChange = { observeChanges = it },
                )
                LabActionRow(
                    listOf(
                        LabAction("Refresh", icon = Icons.Default.Refresh, onClick = {
                            val updated = lab.refresh()
                            feedback = "Refreshed: ${updated.accounts.size} accounts, ${updated.authenticators.size} authenticators"
                        }),
                        LabAction("Choose Account", icon = Icons.Default.ManageAccounts, style = LabActionStyle.OUTLINED, onClick = {
                            chooseAccountLauncher.launch(lab.buildChooseAccountIntent())
                        }),
                    ),
                )
            }
        }

        item {
            LabSectionCard(title = "Query Accounts by Type") {
                LabTextField(filterType, { filterType = it }, "Account Type", monospace = true)
                LabTextField(filterPackage, { filterPackage = it }, "Target Package (optional, API 26+)", monospace = true)
                LabActionRow(
                    listOf(
                        LabAction("Query Type", icon = Icons.Default.Search, onClick = {
                            val results = lab.queryAccountsByType(
                                accountType = filterType.trim(),
                                packageName = filterPackage.trim().ifBlank { null },
                            )
                            filteredAccounts = results
                            feedback = "queryAccountsByType(${filterType.trim()}) -> ${results.size} match(es)"
                        }),
                    ),
                )
                filteredAccounts?.let { matches ->
                    if (matches.isEmpty()) {
                        LabBanner("No accounts matched type '${filterType.trim()}'.", tone = LabTone.NEUTRAL)
                    } else {
                        matches.forEach { entry ->
                            AccountEntryBlock(entry = entry, visibilityLabel = lab.visibilityLabel(entry.visibility))
                        }
                    }
                }
            }
        }

        item {
            LabSectionCard(
                title = "AccountManager API Probes",
                subtitle = "getAccountsAndVisibilityForPackage, getAccountsByTypeAndFeatures, addAccountExplicitly, confirmCredentials",
            ) {
                LabTextField(probeAccountName, { probeAccountName = it }, "Account Name", monospace = true)
                LabTextField(featuresInput, { featuresInput = it }, "Required Features (comma-separated, optional)", monospace = true)
                LabActionRow(
                    listOf(
                        LabAction("Visibility Map (26+)", style = LabActionStyle.TONAL, onClick = {
                            val report = lab.probeAccountsAndVisibilityForPackage(
                                packageName = filterPackage.trim().ifBlank { context.packageName },
                                accountType = filterType.trim(),
                            )
                            probeReport = report
                            feedback = "${report.operation}: ${report.summary}"
                        }),
                        LabAction("By Type & Features", style = LabActionStyle.OUTLINED, onClick = {
                            val features = featuresInput.split(",")
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                                .toTypedArray()
                                .takeIf { it.isNotEmpty() }
                            lab.probeAccountsByTypeAndFeatures(filterType.trim(), features) { report ->
                                probeReport = report
                                feedback = "${report.operation}: ${report.summary}"
                            }
                        }),
                        LabAction("Add Explicitly", style = LabActionStyle.OUTLINED, onClick = {
                            val report = lab.probeAddAccountExplicitly(probeAccountName.trim(), filterType.trim())
                            probeReport = report
                            feedback = "${report.operation}: ${report.summary}"
                        }),
                        LabAction("Confirm Credentials", style = LabActionStyle.OUTLINED, onClick = {
                            lab.probeConfirmCredentials(
                                accountName = probeAccountName.trim(),
                                accountType = filterType.trim(),
                                activity = context as? Activity,
                            ) { report ->
                                probeReport = report
                                feedback = "${report.operation}: ${report.summary}"
                            }
                        }),
                    ),
                )
                probeReport?.let { report ->
                    LabBooleanRow("Probe Succeeded", report.succeeded, trueLabel = "Success", falseLabel = "Failed / Gated")
                    LabKeyValueList(
                        "Operation" to report.operation,
                        "Summary" to report.summary,
                        monospace = true,
                    )
                    LabCodeBlock(text = report.details, title = "Probe Details")
                }
            }
        }

        item {
            LabSectionCard(
                title = "Visible Accounts (${snapshot.accounts.size})",
                subtitle = "AccountManager.accounts",
            ) {
                if (snapshot.accounts.isEmpty()) {
                    LabEmptyState(
                        icon = Icons.Default.AccountCircle,
                        title = "No Visible Accounts",
                        subtitle = "No accounts are visible to this app, or choose an account above to grant visibility.",
                    )
                } else {
                    snapshot.accounts.forEach { entry ->
                        AccountEntryBlock(entry = entry, visibilityLabel = lab.visibilityLabel(entry.visibility))
                    }
                }
            }
        }

        item {
            LabCollapsibleSection(
                title = "Registered Authenticators (${snapshot.authenticators.size})",
                initialExpanded = false,
            ) {
                if (snapshot.authenticators.isEmpty()) {
                    LabBanner("No AuthenticatorDescription entries found.", tone = LabTone.NEUTRAL)
                } else {
                    snapshot.authenticators.forEach { auth ->
                        AuthenticatorEntryBlock(auth)
                    }
                }
            }
        }

        item {
            LabCollapsibleSection(
                title = "ActivityOptions & BlockedNumberContract",
                subtitle = "ActivityOptions (bounds, lockTask, splashStyle) & BlockedNumberContract",
                initialExpanded = false,
            ) {
                LabTextField(
                    value = blockedNumberInput,
                    onValueChange = { blockedNumberInput = it },
                    label = "Phone Number to Check",
                )
                LabActionRow(
                    listOf(
                        LabAction("Inspect Options & Blocked", style = LabActionStyle.OUTLINED, onClick = {
                            optionsAndBlockedReport = lab.inspectActivityOptionsAndBlockedNumbers(blockedNumberInput.trim())
                            feedback = "Inspected ActivityOptions & BlockedNumberContract"
                        }),
                    ),
                )
                optionsAndBlockedReport?.let { rep ->
                    LabBooleanRow(
                        label = "canCurrentUserBlockNumbers",
                        enabled = rep.canCurrentUserBlockNumbers,
                        trueLabel = "Yes",
                        falseLabel = "No",
                    )
                    LabKeyValueList(
                        "ActivityOptions" to rep.activityOptionsSummary,
                        "Bundle Keys Count" to rep.activityOptionsBundleKeysCount.toString(),
                        "Checked Number" to rep.checkedNumber,
                        "Blocked Status" to rep.isNumberBlockedStatus,
                        monospace = true,
                        copyable = true,
                    )
                }
            }
        }

        feedback?.let { msg ->
            item { LabBanner(message = msg, tone = LabTone.INFO) }
        }
    }
}

/** Renders all fields of an [AccountEntry]. */
@Composable
private fun AccountEntryBlock(entry: AccountEntry, visibilityLabel: String) {
    LabKeyValueList(
        "Name" to entry.name,
        "Type" to entry.type,
        "Visibility" to visibilityLabel,
        monospace = true,
    )
    LabBooleanRow("hasAuthToken (oauth2)", entry.hasAuthToken, trueLabel = "Cached", falseLabel = "None")
}

/** Renders all fields of an [AuthenticatorEntry]. */
@Composable
private fun AuthenticatorEntryBlock(entry: AuthenticatorEntry) {
    LabKeyValueList(
        "Type" to entry.type,
        "Package" to entry.packageName,
        "Label Res ID" to "0x${entry.labelId.toString(16)}",
        "Icon Res ID" to "0x${entry.iconId.toString(16)}",
        monospace = true,
    )
    LabBooleanRow("customTokens", entry.customTokens, trueLabel = "true", falseLabel = "false")
}
