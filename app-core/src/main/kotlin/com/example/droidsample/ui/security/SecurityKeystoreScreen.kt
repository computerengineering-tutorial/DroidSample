package com.example.droidsample.ui.security

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.droidsample.security.AndroidKeystoreEngine
import com.example.droidsample.security.BiometricCryptoEngine

/** Navigation tabs within [SecurityKeystoreScreen]. */
private enum class SecurityTab(val title: String) {
    KEYSTORE("Android Keystore"),
    BIOMETRIC("Biometric CryptoObject"),
    DIGEST_ATTESTATION("Digest & Attestation Lab"),
}

/**
 * Interactive Security & Cryptography showcase covering Android Keystore,
 * BiometricPrompt CryptoObject, and Digest / PBKDF2 / X.509 Attestation inspection.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurityKeystoreScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val keystoreEngine = remember(appContext) { AndroidKeystoreEngine(appContext) }
    val biometricEngine = remember(appContext, keystoreEngine) {
        BiometricCryptoEngine(appContext, keystoreEngine)
    }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = SecurityTab.entries

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Security & Keystore") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 16.dp,
            ) {
                tabs.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = {
                            Text(
                                text = tab.title,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        },
                    )
                }
            }

            when (tabs[selectedTabIndex]) {
                SecurityTab.KEYSTORE -> KeystoreTab(keystoreEngine = keystoreEngine)
                SecurityTab.BIOMETRIC -> BiometricCryptoTab(
                    keystoreEngine = keystoreEngine,
                    biometricEngine = biometricEngine,
                )
                SecurityTab.DIGEST_ATTESTATION -> DigestAttestationTab(
                    keystoreEngine = keystoreEngine,
                )
            }
        }
    }
}
