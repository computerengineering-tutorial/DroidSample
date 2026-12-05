package com.example.droidsample.ui.platform36

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.droidsample.platform36.DeviceConfigAndLocaleLab
import com.example.droidsample.platform36.EmbeddedPhotoPickerBridge
import com.example.droidsample.platform36.HealthConnectLab
import com.example.droidsample.platform36.PredictiveBackStateModel
import kotlinx.coroutines.launch

/**
 * Tabs hosted within [Platform36HealthScreen].
 */
private enum class Platform36Tab(val title: String) {
    HEALTH_CONNECT("Health Connect"),
    PHOTO_PICKER("Photo Picker & Access"),
    PREDICTIVE_BACK("Predictive Back"),
    LOCALE_AND_START_INFO("Locale, Grammar & StartInfo"),
    EXTENDED_PLATFORM("Locale & StartInfo Pro")
}

/**
 * Interactive Phase 2 screen showcasing Android 13–16 / API 36 platform capabilities:
 * Health Connect, Photo Picker & Partial Media Access, Predictive Back telemetry,
 * and Per-App Locales, Grammatical Inflection & ApplicationStartInfo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Platform36HealthScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val healthConnectLab = remember(context) { HealthConnectLab(context) }
    val photoPickerBridge = remember(context) { EmbeddedPhotoPickerBridge(context) }
    val predictiveBackModel = remember { PredictiveBackStateModel() }
    val deviceConfigLab = remember(context) { DeviceConfigAndLocaleLab(context) }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val showMessage: (String) -> Unit = remember(snackbarHostState, scope) {
        { message ->
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Platform 36 & Health") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 16.dp
            ) {
                Platform36Tab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = { Text(tab.title) }
                    )
                }
            }

            when (Platform36Tab.entries[selectedTabIndex]) {
                Platform36Tab.HEALTH_CONNECT -> HealthConnectTab(
                    lab = healthConnectLab,
                    onShowMessage = showMessage
                )
                Platform36Tab.PHOTO_PICKER -> PhotoPickerTab(
                    bridge = photoPickerBridge,
                    onShowMessage = showMessage
                )
                Platform36Tab.PREDICTIVE_BACK -> PredictiveBackTab(
                    model = predictiveBackModel,
                    onShowMessage = showMessage
                )
                Platform36Tab.LOCALE_AND_START_INFO -> LocaleAndStartInfoTab(
                    lab = deviceConfigLab,
                    onShowMessage = showMessage
                )
                Platform36Tab.EXTENDED_PLATFORM -> Platform36ExtendedTab(
                    onShowMessage = showMessage
                )
            }
        }
    }
}
