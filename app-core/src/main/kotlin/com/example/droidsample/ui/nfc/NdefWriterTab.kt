package com.example.droidsample.ui.nfc

import android.nfc.NdefMessage
import android.nfc.NdefRecord
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.nfc.NdefPayloadCodec
import com.example.droidsample.nfc.NfcHardwareStatus
import com.example.droidsample.nfc.NfcWriteResult

/**
 * Supported NDEF record payload types in the NDEF writer form.
 */
private enum class NdefRecordInputType(val label: String) {
    TEXT("Text"),
    URI("URI"),
    MIME("MIME"),
    AAR("AAR")
}

/**
 * Interactive NDEF message builder and next-tap tag writer tab powered by [NdefPayloadCodec].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NdefWriterTab(
    hardwareStatus: NfcHardwareStatus,
    isWriteArmed: Boolean,
    writeResult: NfcWriteResult?,
    onArmWrite: (NdefMessage?) -> Unit,
    onClearWriteResult: () -> Unit,
    modifier: Modifier = Modifier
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
    val parsedPreview = remember(stagedMessage) {
        NdefPayloadCodec.parseMessage(stagedMessage)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (writeResult != null) {
            WriteResultBanner(
                result = writeResult,
                onDismiss = onClearWriteResult
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Build NDEF Record",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NdefRecordInputType.entries.forEach { type ->
                        FilterChip(
                            selected = recordType == type,
                            onClick = {
                                recordType = type
                                buildError = null
                            },
                            label = { Text(type.label) }
                        )
                    }
                }

                when (recordType) {
                    NdefRecordInputType.TEXT -> {
                        OutlinedTextField(
                            value = textValue,
                            onValueChange = { textValue = it },
                            label = { Text("Text Payload") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2
                        )
                        OutlinedTextField(
                            value = languageCode,
                            onValueChange = { languageCode = it },
                            label = { Text("Language Code (e.g. en)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    NdefRecordInputType.URI -> {
                        OutlinedTextField(
                            value = uriValue,
                            onValueChange = { uriValue = it },
                            label = { Text("URI (e.g. https://...)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    NdefRecordInputType.MIME -> {
                        OutlinedTextField(
                            value = mimeType,
                            onValueChange = { mimeType = it },
                            label = { Text("MIME Type") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = mimePayload,
                            onValueChange = { mimePayload = it },
                            label = { Text("MIME Payload (UTF-8)") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2
                        )
                    }

                    NdefRecordInputType.AAR -> {
                        OutlinedTextField(
                            value = aarPackage,
                            onValueChange = { aarPackage = it },
                            label = { Text("Android Package Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                buildError?.let { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Button(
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
                                    NdefPayloadCodec.createMime(
                                        mimeType.trim(),
                                        mimePayload.toByteArray(Charsets.UTF_8)
                                    )
                                }
                                NdefRecordInputType.AAR -> {
                                    require(aarPackage.isNotBlank()) { "Package name cannot be empty." }
                                    NdefPayloadCodec.createApplicationRecord(aarPackage.trim())
                                }
                            }
                        }.onSuccess { record ->
                            stagedRecords.add(record)
                        }.onFailure { err ->
                            buildError = err.message ?: "Failed to build NDEF record"
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add ${recordType.label} Record")
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Staged NDEF Message",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        val byteCount = stagedMessage?.toByteArray()?.size ?: 0
                        Text(
                            text = "${stagedRecords.size} record(s) • $byteCount bytes",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (stagedRecords.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                stagedRecords.clear()
                                if (isWriteArmed) onArmWrite(null)
                            }
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clear")
                        }
                    }
                }

                if (parsedPreview.isEmpty()) {
                    Text(
                        text = "Add one or more NDEF records above to preview the encoded message and arm next-tap writing.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    parsedPreview.forEachIndexed { index, parsed ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                ParsedNdefRecordItem(index = index, record = parsed)
                            }
                            IconButton(
                                onClick = {
                                    stagedRecords.removeAt(index)
                                    if (stagedRecords.isEmpty() && isWriteArmed) {
                                        onArmWrite(null)
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Clear, contentDescription = "Remove Record")
                            }
                        }
                    }

                    HorizontalDivider()

                    if (isWriteArmed) {
                        Button(
                            onClick = { onArmWrite(null) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Icon(Icons.Default.Clear, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Cancel Armed Tag Write")
                        }
                        Text(
                            text = "Armed: Tap a writable NDEF or NdefFormatable tag to write.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Button(
                            onClick = { stagedMessage?.let(onArmWrite) },
                            enabled = hardwareStatus.supported && hardwareStatus.enabled && stagedMessage != null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Arm Next-Tap Write")
                        }
                        if (!hardwareStatus.supported || !hardwareStatus.enabled) {
                            Text(
                                text = "NFC must be supported and enabled to arm tag writing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Banner displaying the outcome of an NDEF tag write [result] with a dismiss action.
 */
@Composable
private fun WriteResultBanner(
    result: NfcWriteResult,
    onDismiss: () -> Unit
) {
    val isSuccess = result is NfcWriteResult.Success
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSuccess) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.errorContainer
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (isSuccess) Icons.Default.CheckCircle else Icons.Default.Error,
                    contentDescription = null,
                    tint = if (isSuccess) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    }
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = if (isSuccess) "NDEF Write Succeeded" else "NDEF Write Failed",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val detail = when (result) {
                        is NfcWriteResult.Success ->
                            "Wrote ${result.bytesWritten} bytes to tag ${result.uidHex.ifBlank { "(unknown UID)" }}"
                        is NfcWriteResult.Failure ->
                            result.reason
                    }
                    Text(text = detail, style = MaterialTheme.typography.bodySmall)
                }
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Clear, contentDescription = "Dismiss")
            }
        }
    }
}
