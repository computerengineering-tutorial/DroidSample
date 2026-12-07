package com.example.droidsample.ui.speech

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.speech.MediaSessionInspector
import com.example.droidsample.speech.SpeechAndTtsManager
import com.example.droidsample.speech.TextClassifierAndAssistLab
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab
import kotlinx.coroutines.launch

/**
 * Tabs hosted within [SpeechMediaSessionScreen].
 */
private enum class SpeechMediaTab(val title: String, val icon: ImageVector) {
    /** SpeechRecognizer and TextToSpeech playground tab. */
    SPEECH_AND_TTS("Speech & TTS", Icons.Default.RecordVoiceOver),

    /** Active MediaSession, MediaController, and MediaBrowser inspector tab. */
    MEDIA_SESSION("MediaSession Inspector", Icons.Default.MusicNote),

    /** TextClassificationManager, AssistContent, and VoiceInteractionService lab tab. */
    CLASSIFIER_AND_VOICE("Classifier & Voice", Icons.Default.Psychology),
}

/**
 * Interactive Material 3 screen showcasing [android.speech.SpeechRecognizer],
 * [android.speech.tts.TextToSpeech], [android.media.session.MediaSessionManager],
 * and [android.view.textclassifier.TextClassificationManager].
 */
@Composable
fun SpeechMediaSessionScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val speechAndTtsManager = remember(context) { SpeechAndTtsManager(context) }
    val mediaSessionInspector = remember(context) { MediaSessionInspector(context) }
    val textClassifierLab = remember(context) { TextClassifierAndAssistLab(context) }

    DisposableEffect(speechAndTtsManager, mediaSessionInspector, textClassifierLab) {
        mediaSessionInspector.startObserving()
        onDispose {
            mediaSessionInspector.stopObserving()
            speechAndTtsManager.release()
            textClassifierLab.release()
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

    val tabs = remember {
        SpeechMediaTab.entries.map { LabTab(title = it.title, icon = it.icon) }
    }

    DroidLabScaffold(
        title = "Speech, TTS & MediaSession",
        onBack = onBack,
        modifier = modifier,
        tabs = tabs,
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        snackbarHostState = snackbarHostState,
    ) {
        when (SpeechMediaTab.entries[selectedTabIndex]) {
            SpeechMediaTab.SPEECH_AND_TTS -> SpeechAndTtsTab(
                manager = speechAndTtsManager,
                onShowMessage = showMessage,
            )
            SpeechMediaTab.MEDIA_SESSION -> MediaSessionTab(
                inspector = mediaSessionInspector,
                onShowMessage = showMessage,
            )
            SpeechMediaTab.CLASSIFIER_AND_VOICE -> TextClassifierAndAssistTab(
                lab = textClassifierLab,
                onShowMessage = showMessage,
            )
        }
    }
}
