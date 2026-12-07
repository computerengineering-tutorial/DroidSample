package com.example.droidsample.ui.identity

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Password
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab

/** Tabs available in [IdentityPasskeysScreen]. */
private enum class IdentityTab(val title: String, val icon: ImageVector) {
    Passkeys("Passkeys", Icons.Default.Key),
    Autofill("Autofill", Icons.Default.Password),
    Clipboard("Clipboard", Icons.Default.ContentPaste),
    Accounts("Accounts", Icons.Default.AccountCircle),
}

/**
 * Interactive showcase for Credential Manager / Passkeys, Autofill Diagnostics (API 26+),
 * Sensitive Clipboard management (API 33+), and AccountManager directory inspection.
 */
@Composable
fun IdentityPasskeysScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = IdentityTab.entries

    DroidLabScaffold(
        title = "Identity & Passkeys",
        subtitle = "Credential Manager • Autofill • Clipboard • Accounts",
        onBack = onBack,
        modifier = modifier,
        tabs = tabs.map { LabTab(it.title, it.icon) },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
    ) {
        when (tabs[selectedTabIndex]) {
            IdentityTab.Passkeys -> PasskeysTab()
            IdentityTab.Autofill -> AutofillTab()
            IdentityTab.Clipboard -> ClipboardTab()
            IdentityTab.Accounts -> AccountsTab()
        }
    }
}
