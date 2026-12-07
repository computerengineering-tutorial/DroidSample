package com.example.droidsample.ui.location

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.location.Address
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.droidsample.location.AddressInfo
import com.example.droidsample.location.DistanceCalculator
import com.example.droidsample.location.GeocodingHelper
import com.example.droidsample.location.NativeLocationManager
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Displays forward and reverse geocoding controls and resulting address cards.
 */
@Composable
fun GeocodingView(
    geocodingHelper: GeocodingHelper,
    locationManager: NativeLocationManager,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentLocation by locationManager.currentLocation.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var latInput by remember { mutableStateOf("") }
    var lonInput by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<AddressInfo>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val isAvailable = remember { geocodingHelper.isGeocoderAvailable() }

    LabTabPage(modifier = modifier) {
        item {
            LabBanner(
                title = if (isAvailable) "Geocoder Backend Service Online" else "Geocoder Service Unavailable",
                message = "Supports forward search & Android 13+ asynchronous geocoding",
                tone = if (isAvailable) LabTone.SUCCESS else LabTone.ERROR,
                icon = Icons.Default.LocationOn,
            )
        }
        item {
            LabChipSelector(
                options = listOf(0, 1),
                selected = selectedTab,
                onSelect = { selectedTab = it; results = emptyList(); errorMessage = null },
                labelProvider = { if (it == 0) "Forward (Search)" else "Reverse (Coordinates)" },
            )
        }
        item {
            LabSectionCard(
                title = if (selectedTab == 0) "Forward Geocoding" else "Reverse Geocoding",
                icon = if (selectedTab == 0) Icons.Default.Search else Icons.Default.MyLocation,
            ) {
                if (selectedTab == 0) {
                    LabTextField(searchQuery, { searchQuery = it }, "Search address, place, or landmark", placeholder = "e.g. Empire State Building or Golden Gate")
                    Button(
                        onClick = {
                            if (searchQuery.isNotBlank()) {
                                isLoading = true; errorMessage = null
                                scope.launch {
                                    val result = geocodingHelper.getFromLocationName(searchQuery)
                                    isLoading = false
                                    result.fold(onSuccess = { results = it }, onFailure = { errorMessage = it.localizedMessage ?: "Forward geocoding failed" })
                                }
                            }
                        },
                        enabled = searchQuery.isNotBlank() && !isLoading,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("Geocode Address")
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LabTextField(latInput, { latInput = it }, "Latitude", modifier = Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
                        LabTextField(lonInput, { lonInput = it }, "Longitude", modifier = Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
                    }
                    LabActionRow(
                        listOf(
                            LabAction("Current Fix", icon = Icons.Default.MyLocation, style = LabActionStyle.OUTLINED, onClick = {
                                val loc = currentLocation
                                if (loc != null) { latInput = loc.latitude.toString(); lonInput = loc.longitude.toString() }
                                else Toast.makeText(context, "No location fix available", Toast.LENGTH_SHORT).show()
                            }),
                            LabAction(if (isLoading) "Looking up..." else "Reverse Lookup", enabled = latInput.isNotBlank() && lonInput.isNotBlank() && !isLoading, onClick = {
                                val lat = latInput.toDoubleOrNull()
                                val lon = lonInput.toDoubleOrNull()
                                if (lat != null && lon != null && DistanceCalculator.isValidCoordinate(lat, lon)) {
                                    isLoading = true; errorMessage = null
                                    scope.launch {
                                        val result = geocodingHelper.getFromLocation(lat, lon)
                                        isLoading = false
                                        result.fold(onSuccess = { results = it }, onFailure = { errorMessage = it.localizedMessage ?: "Reverse geocoding failed" })
                                    }
                                } else {
                                    Toast.makeText(context, "Enter valid coordinates (-90..90, -180..180)", Toast.LENGTH_SHORT).show()
                                }
                            }),
                        ),
                    )
                }
            }
        }
        item {
            AnimatedVisibility(visible = errorMessage != null) {
                errorMessage?.let { msg -> LabBanner(message = msg, tone = LabTone.ERROR) }
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Results", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    LabStatusBadge("${results.size}", tone = LabTone.NEUTRAL)
                }
                OutlinedButton(onClick = {
                    val sample = Address(Locale.getDefault()).apply {
                        latitude = currentLocation?.latitude ?: 37.4220; longitude = currentLocation?.longitude ?: -122.0841
                        featureName = "Googleplex"; thoroughfare = "Amphitheatre Pkwy"; subThoroughfare = "1600"
                        locality = "Mountain View"; adminArea = "CA"; postalCode = "94043"; countryName = "United States"; countryCode = "US"
                    }
                    results = listOf(geocodingHelper.mapAddress(sample)); errorMessage = null
                }) { Text("Map Sample Address", style = MaterialTheme.typography.labelSmall) }
            }
        }
        if (results.isEmpty() && !isLoading && errorMessage == null) {
            item { LabEmptyState(Icons.Default.Map, "No Addresses Found", "Enter a search query or coordinates above, or tap Map Sample Address.") }
        } else {
            items(results) { address -> AddressResultCard(address = address) }
        }
    }
}

/**
 * Displays a formatted address result card with coordinates, copy action, and address breakdown.
 */
@Composable
private fun AddressResultCard(address: AddressInfo) {
    val context = LocalContext.current
    val details = listOfNotNull(
        address.thoroughfare?.let { "Street" to it },
        address.locality?.let { "City" to it },
        address.adminArea?.let { "State" to it },
        address.postalCode?.let { "Postal Code" to it },
        address.countryName?.let { "Country" to it },
    )
    LabSectionCard(
        title = address.formattedAddress,
        subtitle = String.format(Locale.US, "%.6f, %.6f", address.latitude, address.longitude),
        icon = Icons.Default.LocationOn,
        headerAction = {
            IconButton(onClick = {
                val text = "${address.formattedAddress}\n${address.latitude}, ${address.longitude}"
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Address", text))
                Toast.makeText(context, "Address copied to clipboard", Toast.LENGTH_SHORT).show()
            }) { Icon(Icons.Default.ContentCopy, contentDescription = "Copy") }
        },
    ) {
        if (details.isNotEmpty()) LabKeyValueList(items = details, copyable = true)
    }
}
