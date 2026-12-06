package com.example.droidsample.ui.identity

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.identity.CredentialResult
import com.example.droidsample.identity.PasskeyCredentialEngine
import kotlinx.coroutines.launch

/**
 * Tab for configuring and exercising Credential Manager passkey registration and sign-in flows.
 */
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

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Credential Manager (FIDO2 / WebAuthn)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "Configure Relying Party & user parameters, inspect generated WebAuthn JSON, and launch passkey registration or sign-in.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Relying Party & User Parameters",
                    style = MaterialTheme.typography.titleSmall
                )
                OutlinedTextField(
                    value = rpId,
                    onValueChange = { rpId = it },
                    label = { Text("RP ID (domain)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = rpName,
                    onValueChange = { rpName = it },
                    label = { Text("RP Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = userId,
                        onValueChange = { userId = it },
                        label = { Text("User ID") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = userDisplayName,
                        onValueChange = { userDisplayName = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username / Handle") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = challenge,
                    onValueChange = { challenge = it },
                    label = { Text("Challenge (Base64URL)") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(
                            onClick = { challenge = engine.generateChallengeBase64Url() }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Regenerate challenge"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Passkey Registration",
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Edit & submit custom JSON",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = useCustomJson,
                        onCheckedChange = { enabled ->
                            useCustomJson = enabled
                            if (enabled && customRegistrationJson.isBlank()) {
                                customRegistrationJson = engine.buildRegistrationRequestJson(
                                    rpId = rpId.trim(),
                                    rpName = rpName.trim(),
                                    userId = userId.trim(),
                                    username = username.trim(),
                                    userDisplayName = userDisplayName.trim(),
                                    challengeBase64Url = challenge.trim()
                                )
                            }
                        }
                    )
                }

                if (useCustomJson) {
                    OutlinedTextField(
                        value = customRegistrationJson,
                        onValueChange = { customRegistrationJson = it },
                        label = { Text("WebAuthn Registration JSON") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val built = engine.buildRegistrationRequestJson(
                                rpId = rpId.trim(),
                                rpName = rpName.trim(),
                                userId = userId.trim(),
                                username = username.trim(),
                                userDisplayName = userDisplayName.trim(),
                                challengeBase64Url = challenge.trim()
                            )
                            previewJson = built
                            if (useCustomJson) {
                                customRegistrationJson = built
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Build Reg JSON")
                    }
                    Button(
                        enabled = !isBusy,
                        onClick = {
                            scope.launch {
                                isBusy = true
                                try {
                                    if (useCustomJson) {
                                        engine.createPasskeyFromJson(
                                            activityContext = activityContext,
                                            requestJson = customRegistrationJson
                                        )
                                    } else {
                                        engine.createPasskey(
                                            activityContext = activityContext,
                                            rpId = rpId.trim(),
                                            rpName = rpName.trim(),
                                            userId = userId.trim(),
                                            username = username.trim(),
                                            userDisplayName = userDisplayName.trim(),
                                            challengeBase64Url = challenge.trim()
                                        )
                                    }
                                } finally {
                                    isBusy = false
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.height(18.dp).width(18.dp)
                            )
                        } else {
                            Icon(Icons.Default.Key, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Create Passkey")
                        }
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Authentication (Passkey / Password)",
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Include saved password option",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = includePasswordOption,
                        onCheckedChange = { includePasswordOption = it }
                    )
                }

                Text(
                    text = "User Verification",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("required", "preferred", "discouraged").forEach { mode ->
                        FilterChip(
                            selected = userVerification == mode,
                            onClick = { userVerification = mode },
                            label = { Text(mode) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            previewJson = engine.buildAuthenticationRequestJson(
                                rpId = rpId.trim(),
                                challengeBase64Url = challenge.trim(),
                                userVerification = userVerification
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Build Auth JSON")
                    }
                    Button(
                        enabled = !isBusy,
                        onClick = {
                            scope.launch {
                                isBusy = true
                                try {
                                    engine.signInWithPasskeyOrPassword(
                                        activityContext = activityContext,
                                        rpId = rpId.trim(),
                                        challengeBase64Url = challenge.trim(),
                                        includePasswordOption = includePasswordOption
                                    )
                                } finally {
                                    isBusy = false
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Sign In")
                    }
                }
            }
        }

        if (previewJson.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Generated Request JSON",
                            style = MaterialTheme.typography.labelLarge
                        )
                        TextButton(onClick = { previewJson = "" }) {
                            Text("Hide")
                        }
                    }
                    Text(
                        text = previewJson,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        CredentialResultCard(
            result = lastResult,
            onClear = { engine.clearLastResult() }
        )
    }
}

/**
 * Card displaying the outcome details of the most recent [CredentialResult].
 */
@Composable
private fun CredentialResultCard(
    result: CredentialResult?,
    onClear: () -> Unit
) {
    var showPassword by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = when (result) {
                is CredentialResult.PasskeyCreated,
                is CredentialResult.PasskeySignedIn,
                is CredentialResult.PasswordSignedIn -> MaterialTheme.colorScheme.primaryContainer
                is CredentialResult.Error -> MaterialTheme.colorScheme.errorContainer
                is CredentialResult.Cancelled -> MaterialTheme.colorScheme.secondaryContainer
                null -> MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Last CredentialResult",
                    style = MaterialTheme.typography.titleSmall
                )
                if (result != null) {
                    IconButton(onClick = onClear) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Clear result"
                        )
                    }
                }
            }

            when (result) {
                null -> Text(
                    text = "No credential operation executed yet.",
                    style = MaterialTheme.typography.bodySmall
                )
                is CredentialResult.PasskeyCreated -> {
                    Text(
                        text = "Passkey Created",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = result.registrationResponseJson,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                }
                is CredentialResult.PasskeySignedIn -> {
                    Text(
                        text = "Passkey Signed In",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = result.authenticationResponseJson,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                }
                is CredentialResult.PasswordSignedIn -> {
                    Text(
                        text = "Password Signed In",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Username: ${result.username}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (showPassword) {
                                "Password: ${result.password}"
                            } else {
                                "Password: ••••••••"
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) {
                                    Icons.Default.VisibilityOff
                                } else {
                                    Icons.Default.Visibility
                                },
                                contentDescription = if (showPassword) "Hide password" else "Show password"
                            )
                        }
                    }
                }
                is CredentialResult.Cancelled -> {
                    Text(
                        text = "Operation Cancelled",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = result.reason ?: "User dismissed the credential prompt.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                is CredentialResult.Error -> {
                    Text(
                        text = "Error${result.errorType?.let { " ($it)" } ?: ""}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = result.message,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

/**
 * Unwraps this [Context] chain to find the hosting [Activity], or returns `null`.
 */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
