package com.example.droidsample.ui.platform36

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.platform36.EmbeddedPhotoPickerBridge
import com.example.droidsample.platform36.PhotoAccessGranularity
import com.example.droidsample.platform36.VisualMediaFilter

/**
 * Interactive tab for configuring and launching the Photo Picker and inspecting media access granularity.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PhotoPickerTab(
    bridge: EmbeddedPhotoPickerBridge,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val capabilities by bridge.capabilities.collectAsStateWithLifecycle()
    var includeVideo by rememberSaveable { mutableStateOf(true) }
    var selectedFilter by rememberSaveable { mutableStateOf(VisualMediaFilter.IMAGE_AND_VIDEO) }
    var mimeTypeInput by rememberSaveable { mutableStateOf("image/gif") }
    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var lastPermissionSummary by rememberSaveable { mutableStateOf<String?>(null) }

    val requiredPermissions = remember(includeVideo, capabilities) {
        bridge.getRequiredMediaPermissions(includeVideo = includeVideo)
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val updated = bridge.refreshCapabilities()
        val grantedCount = results.values.count { it }
        val summary = "Granted $grantedCount/${results.size} • Granularity: ${updated.accessGranularity.name}"
        lastPermissionSummary = summary
        onShowMessage(summary)
    }

    val singlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedUris = listOf(uri)
            onShowMessage("Selected 1 media item")
        } else {
            onShowMessage("Photo Picker dismissed without selection")
        }
    }

    val maxMultiItems = remember(capabilities.maxPickImagesLimit) {
        capabilities.maxPickImagesLimit.coerceIn(2, 10)
    }
    val multiPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = maxMultiItems)
    ) { uris ->
        if (uris.isNotEmpty()) {
            selectedUris = uris
            onShowMessage("Selected ${uris.size} media item(s)")
        } else {
            onShowMessage("Multi-select Photo Picker dismissed")
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Capabilities & Partial Access Card
        Card(modifier = Modifier.fillMaxWidth()) {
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
                        text = "Media Access & Capabilities",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    GranularityBadge(capabilities.accessGranularity)
                }

                Text(
                    text = "System Photo Picker available: ${capabilities.isSystemPhotoPickerAvailable}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Max pick limit: ${capabilities.maxPickImagesLimit} (API ${Build.VERSION.SDK_INT})",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Partial access (API 34+): ${if (capabilities.supportsPartialAccess) "Supported" else "Not supported on API < 34"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!capabilities.isSystemPhotoPickerAvailable) {
                    Text(
                        text = "System Photo Picker is unavailable on this device; requests may fall back to standard document/gallery intents.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                OutlinedButton(
                    onClick = {
                        val updated = bridge.refreshCapabilities()
                        onShowMessage("Access: ${updated.accessGranularity.name}, Max: ${updated.maxPickImagesLimit}")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Refresh Capabilities")
                }
            }
        }

        // Runtime Media Permissions Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Granular Media Permissions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Include video permissions",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = includeVideo,
                        onCheckedChange = { includeVideo = it }
                    )
                }

                Text(
                    text = "Required for API ${Build.VERSION.SDK_INT}:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                requiredPermissions.forEach { perm ->
                    Text(
                        text = "• ${perm.substringAfterLast('.')}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                lastPermissionSummary?.let { summary ->
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                FilledTonalButton(
                    onClick = {
                        runCatching {
                            permissionsLauncher.launch(requiredPermissions)
                        }.onFailure { err ->
                            onShowMessage("Permission request failed: ${err.message}")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Request Media Permissions")
                }
            }
        }

        // System Photo Picker Launcher Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "System Photo Picker",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                Text(
                    text = "VisualMediaFilter",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    VisualMediaFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter.name.replace('_', ' ')) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            runCatching {
                                singlePickerLauncher.launch(
                                    bridge.buildPickVisualMediaRequest(selectedFilter)
                                )
                            }.onFailure { err ->
                                onShowMessage("Photo Picker launch failed: ${err.message}")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Pick Single")
                    }

                    FilledTonalButton(
                        onClick = {
                            runCatching {
                                multiPickerLauncher.launch(
                                    bridge.buildPickVisualMediaRequest(selectedFilter)
                                )
                            }.onFailure { err ->
                                onShowMessage("Multi Photo Picker failed: ${err.message}")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Pick Multiple (≤$maxMultiItems)")
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Text(
                    text = "Single MIME Type Request",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("image/gif", "image/png", "video/mp4").forEach { preset ->
                        AssistChip(
                            onClick = { mimeTypeInput = preset },
                            label = { Text(preset) }
                        )
                    }
                }

                OutlinedTextField(
                    value = mimeTypeInput,
                    onValueChange = { mimeTypeInput = it },
                    label = { Text("MIME type") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = {
                        val trimmed = mimeTypeInput.trim()
                        if (trimmed.isEmpty()) {
                            onShowMessage("Enter a valid MIME type (e.g. image/gif)")
                        } else {
                            runCatching {
                                singlePickerLauncher.launch(
                                    bridge.buildSingleMimeTypeRequest(trimmed)
                                )
                            }.onFailure { err ->
                                onShowMessage("MIME picker failed: ${err.message}")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Pick by MIME Type")
                }
            }
        }

        // Selected Media Results
        Card(modifier = Modifier.fillMaxWidth()) {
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
                        text = "Selected Media (${selectedUris.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (selectedUris.isNotEmpty()) {
                        OutlinedButton(onClick = { selectedUris = emptyList() }) {
                            Text("Clear")
                        }
                    }
                }

                if (selectedUris.isEmpty()) {
                    Text(
                        text = "No media URIs selected yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    selectedUris.forEachIndexed { index, uri ->
                        Text(
                            text = "${index + 1}. $uri",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

/**
 * Renders a badge displaying the current [PhotoAccessGranularity].
 */
@Composable
private fun GranularityBadge(granularity: PhotoAccessGranularity) {
    val (containerColor, contentColor) = when (granularity) {
        PhotoAccessGranularity.FULL ->
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        PhotoAccessGranularity.PARTIAL_USER_SELECTED ->
            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        PhotoAccessGranularity.DENIED ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }
    Surface(
        color = containerColor,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = granularity.name,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
