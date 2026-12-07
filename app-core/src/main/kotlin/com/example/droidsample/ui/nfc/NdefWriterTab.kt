package com.example.droidsample.ui.nfc

import android.nfc.NdefMessage
import android.nfc.NdefRecord
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.nfc.NdefPayloadCodec
import com.example.droidsample.nfc.NfcHardwareStatus
import com.example.droidsample.nfc.NfcWriteResult
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Supported NDEF record payload types in the NDEF writer form.
 *
 * @property label Human-readable record type caption.
 */
private enum class NdefRecordInputType(val label: String) {
    /** Well-known UTF-8 text record (`RTD_TEXT`). */
    TEXT("Text"),

    /** Well-known URI record (`RTD_URI`). */
    URI("URI"),

    /** RFC 2046 MIME media record (`TNF_MIME_MEDIA`). */
    MIME("MIME"),

    /** Android Application Record (`AAR`). */
    AAR("AAR"),
}

/**
 * Interactive NDEF message builder and next-tap tag writer tab powered by [NdefPayloadCodec].
 */
@Composable
fun NdefWriterTab(
    hardwareStatus: NfcHardwareStatus,
    isWriteArmed: Boolean,
    writeResult: NfcWriteResult?,
    onArmWrite: (NdefMessage?) -> Unit,
    onClearWriteResult: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var recordType by remember { mutableStateOf(NdefRecordInputType.TEXT) }
    var textValue by remember { mutableStateOf("Hello from DroidSample NFC") }
    var languageCode by remember { mutableStateOf("en") }
    var uriValue by remember { mutableStateOf("https://developer.android.com/nfc") }
    var mimeType by remember { mutableStateOf("application/vnd.droidsample.note") }
    var mimePayload by remember { mutableStateOf("{\"lab\":\"nfc\"}") }
    var aarPackage by remember(context) { mutableStateOf(context.packageName) }
    var buildError by remember { mutableStateOf<String?>(null) }

    val stagedRecords = remember { mutableStateListOf<NdefRecord>() }
    val stagedMessage = remember(stagedRecords.size, stagedRecords.toList()) {
        if (stagedRecords.isNotEmpty()) NdefPayloadCodec.buildMessage(stagedRecords) else null
    }
    val parsedPreview = remember(stagedMessage) { NdefPayloadCodec.parseMessage(stagedMessage) }

    LabScrollPage(modifier = modifier) {
        writeResult?.let { result ->
            val isSuccess = result is NfcWriteResult.Success
            LabBanner(
                title = if (isSuccess) "NDEF Write Succeeded" else "NDEF Write Failed",
                message = when (result) {
                    is NfcWriteResult.Success -> "Wrote ${result.bytesWritten} bytes to tag ${result.uidHex.ifBlank { "(unknown UID)" }}"
                    is NfcWriteResult.Failure -> buildString {
                        append(result.reason)
                        result.cause?.let { err ->
                            append("\nCause: ")
                            append(err.javaClass.simpleName)
                            err.message?.let { msg -> append(" ($msg)") }
                        }
                    }
                },
                tone = if (isSuccess) LabTone.SUCCESS else LabTone.ERROR,
                actionLabel = "Dismiss",
                onAction = onClearWriteResult,
            )
        }

        LabSectionCard(title = "Build NDEF Record", icon = Icons.Default.Add) {
            LabChipSelector(
                options = NdefRecordInputType.entries,
                selected = recordType,
                onSelect = {
                    recordType = it
                    buildError = null
                },
                labelProvider = { it.label },
            )

            when (recordType) {
                NdefRecordInputType.TEXT -> {
                    LabTextField(textValue, { textValue = it }, "Text Payload", singleLine = false)
                    LabTextField(languageCode, { languageCode = it }, "Language Code (e.g. en)")
                }
                NdefRecordInputType.URI -> LabTextField(uriValue, { uriValue = it }, "URI (e.g. https://...)")
                NdefRecordInputType.MIME -> {
                    LabTextField(mimeType, { mimeType = it }, "MIME Type")
                    LabTextField(mimePayload, { mimePayload = it }, "MIME Payload (UTF-8)", singleLine = false)
                }
                NdefRecordInputType.AAR -> LabTextField(aarPackage, { aarPackage = it }, "Android Package Name")
            }

            buildError?.let { LabBanner(it, tone = LabTone.ERROR) }

            LabActionRow(
                listOf(
                    LabAction(
                        label = "Add ${recordType.label} Record",
                        icon = Icons.Default.Add,
                        onClick = {
                            buildError = null
                            runCatching {
                                when (recordType) {
                                    NdefRecordInputType.TEXT -> {
                                        require(textValue.isNotBlank()) { "Text payload cannot be empty." }
                                        NdefPayloadCodec.createTextRecord(textValue, languageCode)
                                    }
                                    NdefRecordInputType.URI -> {
                                        require(uriValue.isNotBlank()) { "URI cannot be empty." }
                                        NdefPayloadCodec.createUri(uriValue.trim())
                                    }
                                    NdefRecordInputType.MIME -> {
                                        require(mimeType.isNotBlank()) { "MIME type cannot be empty." }
                                        NdefPayloadCodec.createMime(mimeType.trim(), mimePayload.toByteArray(Charsets.UTF_8))
                                    }
                                    NdefRecordInputType.AAR -> {
                                        require(aarPackage.isNotBlank()) { "Package name cannot be empty." }
                                        NdefPayloadCodec.createApplicationRecord(aarPackage.trim())
                                    }
                                }
                            }.onSuccess { stagedRecords.add(it) }
                                .onFailure { buildError = it.message ?: "Failed to build NDEF record" }
                        },
                    ),
                ),
            )
        }

        val byteCount = stagedMessage?.toByteArray()?.size ?: 0
        LabSectionCard(
            title = "Staged NDEF Message",
            subtitle = "${stagedRecords.size} record(s) • $byteCount bytes",
            icon = Icons.Default.EditNote,
            badge = {
                if (isWriteArmed) LabStatusBadge("Armed", LabTone.INFO)
                else LabStatusBadge("${stagedRecords.size}", LabTone.NEUTRAL)
            },
            headerAction = if (stagedRecords.isNotEmpty()) {
                {
                    IconButton(
                        onClick = {
                            stagedRecords.clear()
                            if (isWriteArmed) onArmWrite(null)
                        },
                    ) { Icon(Icons.Default.Delete, contentDescription = "Clear") }
                }
            } else null,
        ) {
            if (parsedPreview.isEmpty()) {
                LabEmptyState(
                    icon = Icons.Default.EditNote,
                    title = "No Staged Records",
                    subtitle = "Add one or more NDEF records above to preview the encoded message and arm next-tap writing.",
                )
            } else {
                parsedPreview.forEachIndexed { index, parsed ->
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Box(modifier = Modifier.weight(1f)) {
                            ParsedNdefRecordItem(index = index, record = parsed)
                        }
                        IconButton(
                            onClick = {
                                stagedRecords.removeAt(index)
                                if (stagedRecords.isEmpty() && isWriteArmed) onArmWrite(null)
                            },
                        ) { Icon(Icons.Default.Clear, contentDescription = "Remove Record") }
                    }
                }

                HorizontalDivider()

                if (isWriteArmed) {
                    LabBanner("Armed: Tap a writable NDEF or NdefFormatable tag to write.", tone = LabTone.INFO)
                    LabActionRow(listOf(LabAction("Cancel Armed Tag Write", { onArmWrite(null) }, Icons.Default.Clear, LabActionStyle.DESTRUCTIVE)))
                } else {
                    LabActionRow(
                        listOf(
                            LabAction(
                                label = "Arm Next-Tap Write",
                                icon = Icons.AutoMirrored.Filled.Send,
                                enabled = hardwareStatus.supported && hardwareStatus.enabled && stagedMessage != null,
                                onClick = { stagedMessage?.let(onArmWrite) },
                            ),
                        ),
                    )
                    if (!hardwareStatus.supported || !hardwareStatus.enabled) {
                        LabBanner("NFC must be supported and enabled to arm tag writing.", tone = LabTone.WARNING)
                    }
                }
            }
        }
    }
}
