package com.example.droidsample.ui.speech

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.speech.MediaSessionInspector
import com.example.droidsample.speech.SpeechAndTtsManager
import kotlinx.coroutines.launch

/**
 * Tabs hosted within [SpeechMediaSessionScreen].
 */
private enum class SpeechMediaTab(val title: String) {
    SPEECH_AND_TTS("Speech & TTS"),
    MEDIA_SESSION("MediaSession Inspector")
}

/**
 * Interactive Material 3 screen showcasing [android.speech.SpeechRecognizer],
 * [android.speech.tts.TextToSpeech], and [android.media.session.MediaSessionManager].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeechMediaSessionScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val speechAndTtsManager = remember(context) { SpeechAndTtsManager(context) }
    val mediaSessionInspector = remember(context) { MediaSessionInspector(context) }

    DisposableEffect(speechAndTtsManager, mediaSessionInspector) {
        mediaSessionInspector.startObserving()
        onDispose {
            mediaSessionInspector.stopObserving()
            speechAndTtsManager.release()
        }
    }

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
                title = { Text("Speech, TTS & MediaSession") },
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
            PrimaryTabRow(selectedTabIndex = selectedTabIndex) {
                SpeechMediaTab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = { Text(tab.title) }
                    )
                }
            }

            when (SpeechMediaTab.entries[selectedTabIndex]) {
                SpeechMediaTab.SPEECH_AND_TTS -> SpeechAndTtsTab(
                    manager = speechAndTtsManager,
                    onShowMessage = showMessage
                )
                SpeechMediaTab.MEDIA_SESSION -> MediaSessionTab(
                    inspector = mediaSessionInspector,
                    onShowMessage = showMessage
                )
            }
        }
    }
}
