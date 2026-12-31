package com.example.droidsample.ui.sms

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.droidsample.sms.OtpDetectionResult
import com.example.droidsample.sms.OtpParser
import com.example.droidsample.sms.SmsRetrieverHelper
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.flow.collectLatest

/**
 * Composable lab for testing zero-permission OTP verification via the SMS Retriever API, User
 * Consent flow, and an interactive OTP message parsing sandbox.
 */
@Composable
fun SmsVerificationView(
    retrieverHelper: SmsRetrieverHelper,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var otpDigits by remember { mutableStateOf(List(6) { "" }) }
    var detectedEvent by remember { mutableStateOf<OtpDetectionResult?>(null) }
    var sandboxMessage by remember {
        mutableStateOf("<#> 741952 is your DroidSample verification code. Valid for 10 minutes. FA+9qCX9VSu")
    }

    val isRetrieverActive by retrieverHelper.isRetrieverActive.collectAsState()
    val isConsentActive by retrieverHelper.isConsentActive.collectAsState()
    val appSignatures = remember { SmsRetrieverHelper.getAppSignatures(context) }
    val realAppHash = appSignatures.firstOrNull()
    val displayHash = realAppHash ?: "Unavailable (debug/unsigned build)"
    val simulationHash = realAppHash ?: "SAMPLEHASH1"

    LaunchedEffect(retrieverHelper) {
        retrieverHelper.otpEvents.collectLatest { event ->
            detectedEvent = event
            otpDigits = List(6) { idx -> event.otpCode.getOrNull(idx)?.toString().orEmpty() }
        }
    }

    val sandboxOtp = remember(sandboxMessage) { OtpParser.extractOtp(sandboxMessage) }
    val sandboxSender = remember(sandboxMessage) { OtpParser.extractSenderTag(sandboxMessage) }
    val sandboxHash = remember(sandboxMessage) { OtpParser.extractAppHash(sandboxMessage) }

    LabTabPage(modifier = modifier) {
        item {
            LabBanner(
                title = "SMS Retriever & Zero-Permission OTP Lab",
                message = "Automated OTP detection without READ_SMS or RECEIVE_SMS via Google Play Services SMS Retriever and User Consent APIs.",
                tone = LabTone.INFO,
            )
        }
        item {
            LabInfoSection(
                "App Signature & Listener Status",
                "11-Char App Hash" to displayHash,
                "SMS Retriever Client" to if (isRetrieverActive) "Active" else "Idle",
                "SMS User Consent API" to if (isConsentActive) "Active" else "Idle",
                subtitle = "Tap the hash row to copy and append to server verification SMS",
                icon = Icons.Default.Key,
                monospace = true,
                copyable = true,
            )
        }
        item {
            LabSectionCard("Verification Code", icon = Icons.Default.Password) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(6) { idx -> OtpDigitBox(otpDigits.getOrElse(idx) { "" }) }
                }
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Simulate Auto-Fill",
                            onClick = {
                                retrieverHelper.simulateVerificationSms(
                                    otpCode = (100000..999999).random().toString(),
                                    serviceName = "DroidAuth",
                                    hash = simulationHash,
                                )
                            },
                            icon = Icons.Default.Autorenew,
                        ),
                        LabAction("Clear", { otpDigits = List(6) { "" } }, style = LabActionStyle.OUTLINED),
                    ),
                )
            }
        }
        detectedEvent?.let { event ->
            item {
                LabSectionCard(
                    title = "OTP Detected: ${event.otpCode}",
                    badge = { LabStatusBadge("Source: ${event.source}", LabTone.PRIMARY) },
                ) {
                    LabKeyValueRow("Detected At", LabFormatters.formatTimestamp(event.timestamp, withDate = true), monospace = true)
                    event.senderTag?.let { LabKeyValueRow("Sender", it) }
                    LabCodeBlock(event.fullMessage, title = "Detected SMS Payload")
                }
            }
        }
        item {
            LabSectionCard("API Listener Controls", icon = Icons.Default.Sensors) {
                val listeners = listOf(
                    Triple("SMS Retriever Client", "Requires 11-char hash, 0 user clicks", isRetrieverActive to { retrieverHelper.startSmsRetriever() }),
                    Triple("SMS User Consent API", "No hash needed, prompts 1-tap dialog", isConsentActive to { retrieverHelper.startUserConsent() }),
                )
                listeners.forEach { (title, desc, stateAction) ->
                    val (active, startAction) = stateAction
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(desc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        LabActionRow(
                            modifier = Modifier.weight(0.45f),
                            actions = listOf(
                                LabAction(
                                    label = if (active) "Stop" else "Start",
                                    style = if (active) LabActionStyle.DESTRUCTIVE else LabActionStyle.FILLED,
                                    onClick = { if (active) retrieverHelper.stopRetriever() else startAction() },
                                ),
                            ),
                        )
                    }
                }
            }
        }
        item {
            LabSectionCard(
                title = "Regex Token Extraction Sandbox",
                subtitle = "Paste any incoming bank, telecom, or service message to test token parsing",
                icon = Icons.Default.Code,
            ) {
                LabTextField(sandboxMessage, { sandboxMessage = it }, "Test SMS Payload", singleLine = false, monospace = true)
                LabKeyValueRow("Extracted OTP", sandboxOtp ?: "None found", monospace = true, tone = if (sandboxOtp != null) LabTone.SUCCESS else LabTone.ERROR)
                LabKeyValueList("Detected Sender" to (sandboxSender ?: "None"), "Extracted App Hash" to (sandboxHash ?: "None"), monospace = true)
            }
        }
    }
}

/**
 * Animated single-digit box used to display one character of a verification OTP code.
 */
@Composable
fun OtpDigitBox(digit: String) {
    val borderColor by animateColorAsState(
        targetValue = if (digit.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        animationSpec = tween(durationMillis = 250),
        label = "otpBorder",
    )
    Surface(
        shape = RoundedCornerShape(DroidSpacing.badgeCorner),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.size(44.dp).border(2.dp, borderColor, RoundedCornerShape(DroidSpacing.badgeCorner)),
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(digit, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
}
