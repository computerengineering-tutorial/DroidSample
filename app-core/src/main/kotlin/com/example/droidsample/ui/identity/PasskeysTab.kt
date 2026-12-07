package com.example.droidsample.ui.identity

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.identity.CredentialResult
import com.example.droidsample.identity.PasskeyCredentialEngine
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.launch

/** Tab for configuring and exercising Credential Manager passkey registration and sign-in flows. */
@Composable
internal fun PasskeysTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activityContext = remember(context) { context.findActivity() ?: context }
    val engine = remember(context) { PasskeyCredentialEngine(context) }
    val lastResult by engine.lastResult.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var rpId by rememberSaveable { mutableStateOf("example.com") }
    var rpName by rememberSaveable { mutableStateOf("DroidSample Demo") }
    var userId by rememberSaveable { mutableStateOf("user-001") }
    var username by rememberSaveable { mutableStateOf("alex@example.com") }
    var userDisplayName by rememberSaveable { mutableStateOf("Alex Rivera") }
    var challenge by rememberSaveable { mutableStateOf(engine.generateChallengeBase64Url()) }

    var includePasswordOption by rememberSaveable { mutableStateOf(true) }
    var userVerification by rememberSaveable { mutableStateOf("required") }
    var useCustomJson by rememberSaveable { mutableStateOf(false) }
    var customRegistrationJson by rememberSaveable { mutableStateOf("") }
    var previewJson by rememberSaveable { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }

    fun buildRegJson(): String = engine.buildRegistrationRequestJson(
        rpId = rpId.trim(),
        rpName = rpName.trim(),
        userId = userId.trim(),
        username = username.trim(),
        userDisplayName = userDisplayName.trim(),
        challengeBase64Url = challenge.trim(),
    )

    LabTabPage(modifier = modifier) {
        item {
            LabBanner(
                title = "Credential Manager (FIDO2 / WebAuthn)",
                message = "Configure Relying Party & user parameters, inspect generated WebAuthn JSON, and launch passkey registration or sign-in.",
                tone = LabTone.INFO,
                icon = Icons.Default.Key,
            )
        }

        item {
            LabSectionCard(title = "Relying Party & User Parameters") {
                LabTextField(rpId, { rpId = it }, "RP ID (domain)")
                LabTextField(rpName, { rpName = it }, "RP Name")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabTextField(userId, { userId = it }, "User ID", modifier = Modifier.weight(1f))
                    LabTextField(userDisplayName, { userDisplayName = it }, "Display Name", modifier = Modifier.weight(1f))
                }
                LabTextField(username, { username = it }, "Username / Handle")
                LabTextField(
                    value = challenge,
                    onValueChange = { challenge = it },
                    label = "Challenge (Base64URL)",
                    monospace = true,
                    trailingIcon = {
                        IconButton(onClick = { challenge = engine.generateChallengeBase64Url() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Regenerate challenge")
                        }
                    },
                )
            }
        }

        item {
            LabSectionCard(title = "Passkey Registration") {
                LabSwitchRow(
                    title = "Edit & submit custom JSON",
                    checked = useCustomJson,
                    onCheckedChange = { enabled ->
                        useCustomJson = enabled
                        if (enabled && customRegistrationJson.isBlank()) customRegistrationJson = buildRegJson()
                    },
                )
                if (useCustomJson) {
                    LabTextField(customRegistrationJson, { customRegistrationJson = it }, "WebAuthn Registration JSON", singleLine = false, monospace = true)
                }
                LabActionRow(
                    listOf(
                        LabAction("Build Reg JSON", style = LabActionStyle.OUTLINED, onClick = {
                            val built = buildRegJson()
                            previewJson = built
                            if (useCustomJson) customRegistrationJson = built
                        }),
                        LabAction(if (isBusy) "Creating..." else "Create Passkey", icon = Icons.Default.Key, enabled = !isBusy, onClick = {
                            scope.launch {
                                isBusy = true
                                try {
                                    if (useCustomJson) {
                                        engine.createPasskeyFromJson(activityContext = activityContext, requestJson = customRegistrationJson)
                                    } else {
                                        engine.createPasskey(
                                            activityContext = activityContext,
                                            rpId = rpId.trim(),
                                            rpName = rpName.trim(),
                                            userId = userId.trim(),
                                            username = username.trim(),
                                            userDisplayName = userDisplayName.trim(),
                                            challengeBase64Url = challenge.trim(),
                                        )
                                    }
                                } finally {
                                    isBusy = false
                                }
                            }
                        }),
                    ),
                )
            }
        }

        item {
            LabSectionCard(title = "Authentication (Passkey / Password)") {
                LabSwitchRow("Include saved password option", includePasswordOption, { includePasswordOption = it })
                LabChipSelector(listOf("required", "preferred", "discouraged"), userVerification, { userVerification = it }, { it })
                LabActionRow(
                    listOf(
                        LabAction("Build Auth JSON", style = LabActionStyle.OUTLINED, onClick = {
                            previewJson = engine.buildAuthenticationRequestJson(
                                rpId = rpId.trim(),
                                challengeBase64Url = challenge.trim(),
                                userVerification = userVerification,
                            )
                        }),
                        LabAction("Sign In", icon = Icons.AutoMirrored.Filled.Login, enabled = !isBusy, onClick = {
                            scope.launch {
                                isBusy = true
                                try {
                                    engine.signInWithPasskeyOrPassword(
                                        activityContext = activityContext,
                                        rpId = rpId.trim(),
                                        challengeBase64Url = challenge.trim(),
                                        includePasswordOption = includePasswordOption,
                                    )
                                } finally {
                                    isBusy = false
                                }
                            }
                        }),
                    ),
                )
            }
        }

        if (previewJson.isNotEmpty()) {
            item {
                LabSectionCard(
                    title = "Generated Request JSON",
                    headerAction = { TextButton(onClick = { previewJson = "" }) { Text("Hide") } },
                ) {
                    LabCodeBlock(previewJson)
                }
            }
        }

        item {
            CredentialResultCard(result = lastResult, onClear = { engine.clearLastResult() })
        }
    }
}

/** Card displaying the outcome details of the most recent [CredentialResult]. */
@Composable
private fun CredentialResultCard(result: CredentialResult?, onClear: () -> Unit) {
    var showPassword by remember { mutableStateOf(false) }
    val (badgeText, tone) = when (result) {
        is CredentialResult.PasskeyCreated -> "Passkey Created" to LabTone.SUCCESS
        is CredentialResult.PasskeySignedIn -> "Passkey Signed In" to LabTone.SUCCESS
        is CredentialResult.PasswordSignedIn -> "Password Signed In" to LabTone.SUCCESS
        is CredentialResult.Cancelled -> "Cancelled" to LabTone.WARNING
        is CredentialResult.Error -> "Error" to LabTone.ERROR
        null -> "Idle" to LabTone.NEUTRAL
    }

    LabSectionCard(
        title = "Last CredentialResult",
        tone = tone,
        badge = { LabStatusBadge(badgeText, tone) },
        headerAction = if (result != null) {
            { IconButton(onClick = onClear) { Icon(Icons.Default.Clear, contentDescription = "Clear result") } }
        } else null,
    ) {
        when (result) {
            null -> LabBanner("No credential operation executed yet.", tone = LabTone.NEUTRAL)
            is CredentialResult.PasskeyCreated -> LabCodeBlock(result.registrationResponseJson, title = "Registration Response JSON")
            is CredentialResult.PasskeySignedIn -> LabCodeBlock(result.authenticationResponseJson, title = "Authentication Response JSON")
            is CredentialResult.PasswordSignedIn -> {
                LabKeyValueRow("Username", result.username, monospace = true, copyable = true)
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    LabKeyValueRow("Password", if (showPassword) result.password else "••••••••", monospace = true, modifier = Modifier.weight(1f))
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showPassword) "Hide password" else "Show password",
                        )
                    }
                }
            }
            is CredentialResult.Cancelled -> LabBanner(result.reason ?: "User dismissed the credential prompt.", tone = LabTone.WARNING)
            is CredentialResult.Error -> LabBanner(result.message, title = result.errorType ?: "Error", tone = LabTone.ERROR)
        }
    }
}

/** Unwraps this [Context] chain to find the hosting [Activity], or returns `null`. */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
