package com.example.droidsample.ui.security

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.security.AndroidKeystoreEngine
import com.example.droidsample.security.BiometricCryptoEngine
import com.example.droidsample.security.PlatformSecurityLab
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab

/** Navigation tabs within [SecurityKeystoreScreen]. */
private enum class SecurityTab(val title: String, val icon: ImageVector) {
    KEYSTORE("Keystore", Icons.Default.Key),
    BIOMETRIC("Biometric", Icons.Default.Fingerprint),
    DIGEST_ATTESTATION("Digest & Attestation", Icons.Default.VerifiedUser),
    PLATFORM_SECURITY("Platform Security", Icons.Default.Shield),
}

/**
 * Interactive Security & Cryptography showcase covering Android Keystore,
 * BiometricPrompt CryptoObject, Digest / PBKDF2 / X.509 Attestation inspection,
 * and Platform Security APIs (API 28–36).
 */
@Composable
fun SecurityKeystoreScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val appContext = LocalContext.current.applicationContext
    val keystoreEngine = remember(appContext) { AndroidKeystoreEngine(appContext) }
    val biometricEngine = remember(appContext, keystoreEngine) {
        BiometricCryptoEngine(appContext, keystoreEngine)
    }
    val platformLab = remember(appContext) { PlatformSecurityLab(appContext) }
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = SecurityTab.entries

    DroidLabScaffold(
        title = "Security & Keystore",
        subtitle = "Keystore • Biometric CryptoObject • Platform Security",
        onBack = onBack,
        modifier = modifier,
        tabs = tabs.map { LabTab(it.title, it.icon) },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
    ) {
        when (tabs[selectedTabIndex]) {
            SecurityTab.KEYSTORE -> KeystoreTab(keystoreEngine = keystoreEngine)
            SecurityTab.BIOMETRIC -> BiometricCryptoTab(keystoreEngine = keystoreEngine, biometricEngine = biometricEngine)
            SecurityTab.DIGEST_ATTESTATION -> DigestAttestationTab(keystoreEngine = keystoreEngine)
            SecurityTab.PLATFORM_SECURITY -> PlatformSecurityTab(platformLab = platformLab, keystoreEngine = keystoreEngine)
        }
    }
}
