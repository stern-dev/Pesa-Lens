package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.ai.VoiceDraftMerger
import com.example.domain.ai.VoiceInputPreferences
import com.example.domain.ai.VoiceSpeechLanguage

@Stable
class AskAiVoiceController internal constructor(
    private val context: Context,
    initialLanguage: VoiceSpeechLanguage,
    private val startListeningAction: () -> Unit,
    private val stopListeningAction: () -> Unit,
    private val requestPermissionAction: () -> Unit
) {
    var isListening by mutableStateOf(false)
        internal set
    var rmsLevel by mutableFloatStateOf(0f)
        internal set
    var selectedLanguage by mutableStateOf(initialLanguage)
        internal set
    var errorMessage by mutableStateOf<String?>(null)
        internal set
    var permissionDeniedPermanently by mutableStateOf(false)
        internal set

    fun selectLanguage(language: VoiceSpeechLanguage) {
        if (isListening) {
            stopListeningAction()
        }
        selectedLanguage = language
        errorMessage = null
        VoiceInputPreferences.setSpeechLanguage(context, language)
    }

    fun toggleMic() {
        errorMessage = null
        if (isListening) {
            stopListeningAction()
            return
        }
        val hasAudioPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasAudioPermission) {
            permissionDeniedPermanently = false
            startListeningAction()
        } else {
            requestPermissionAction()
        }
    }

    fun stopListening() {
        if (isListening) {
            stopListeningAction()
        }
    }

    fun dismissError() {
        errorMessage = null
        permissionDeniedPermanently = false
    }

    fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}

@Composable
fun rememberAskAiVoiceController(
    currentDraft: String,
    onDraftChange: (String) -> Unit
): AskAiVoiceController {
    val context = LocalContext.current
    val latestDraft by rememberUpdatedState(currentDraft)
    val latestOnDraftChange by rememberUpdatedState(onDraftChange)

    val initialLang = remember(context) {
        VoiceInputPreferences.getSpeechLanguage(context)
    }

    var draftPrefix by remember { mutableStateOf("") }
    var recognizerRef by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var suppressCancelError by remember { mutableStateOf(false) }

    val controllerHolder = remember { arrayOfNulls<AskAiVoiceController>(1) }

    val fallbackActivityLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val controller = controllerHolder[0] ?: return@rememberLauncherForActivityResult
        controller.isListening = false
        controller.rmsLevel = 0f
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                .orEmpty()
            if (spoken.isNotBlank()) {
                latestOnDraftChange(
                    VoiceDraftMerger.mergeDraftWithTranscript(draftPrefix, spoken)
                )
            }
        }
    }

    val buildRecognizerIntent: (VoiceSpeechLanguage) -> Intent = { lang ->
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.bcp47Tag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang.bcp47Tag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
    }

    val startListeningImpl: () -> Unit = start@{
        val controller = controllerHolder[0] ?: return@start
        draftPrefix = latestDraft
        controller.errorMessage = null

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            val fallbackIntent = buildRecognizerIntent(controller.selectedLanguage)
            val canResolveFallback = context.packageManager.resolveActivity(fallbackIntent, 0) != null
            if (canResolveFallback) {
                controller.isListening = true
                runCatching { fallbackActivityLauncher.launch(fallbackIntent) }
                    .onFailure {
                        controller.isListening = false
                        controller.errorMessage = context.getString(R.string.voice_service_unavailable)
                    }
            } else {
                controller.isListening = false
                controller.errorMessage = context.getString(R.string.voice_service_unavailable)
            }
            return@start
        }

        val recognizer = recognizerRef ?: SpeechRecognizer.createSpeechRecognizer(context).also { instance ->
            instance.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    suppressCancelError = false
                    controller.isListening = true
                    controller.errorMessage = null
                }

                override fun onBeginningOfSpeech() {
                    controller.isListening = true
                }

                override fun onRmsChanged(rmsdB: Float) {
                    controller.rmsLevel = VoiceDraftMerger.normalizeRmsDb(rmsdB)
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    controller.rmsLevel = 0f
                }

                override fun onError(error: Int) {
                    controller.isListening = false
                    controller.rmsLevel = 0f
                    if (suppressCancelError && (
                            error == SpeechRecognizer.ERROR_CLIENT ||
                                error == SpeechRecognizer.ERROR_NO_MATCH ||
                                error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                            )
                    ) {
                        suppressCancelError = false
                        return
                    }
                    suppressCancelError = false
                    controller.errorMessage = VoiceDraftMerger.mapSpeechErrorMessage(
                        errorCode = error,
                        language = controller.selectedLanguage
                    )
                }

                override fun onResults(results: Bundle?) {
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (spoken.isNotBlank()) {
                        latestOnDraftChange(
                            VoiceDraftMerger.mergeDraftWithTranscript(draftPrefix, spoken)
                        )
                    }
                    controller.isListening = false
                    controller.rmsLevel = 0f
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        latestOnDraftChange(
                            VoiceDraftMerger.mergeDraftWithTranscript(draftPrefix, partial)
                        )
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            recognizerRef = instance
        }

        suppressCancelError = false
        controller.isListening = true
        runCatching {
            recognizer.startListening(buildRecognizerIntent(controller.selectedLanguage))
        }.onFailure {
            controller.isListening = false
            controller.rmsLevel = 0f
            controller.errorMessage = context.getString(R.string.voice_service_unavailable)
        }
    }

    val stopListeningImpl: () -> Unit = {
        val controller = controllerHolder[0]
        suppressCancelError = true
        runCatching { recognizerRef?.stopListening() }
        controller?.isListening = false
        controller?.rmsLevel = 0f
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val controller = controllerHolder[0] ?: return@rememberLauncherForActivityResult
        if (granted) {
            controller.permissionDeniedPermanently = false
            controller.errorMessage = null
            startListeningImpl()
        } else {
            val activity = context as? Activity
            val shouldShowRationale = activity?.let {
                ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.RECORD_AUDIO)
            } ?: true
            controller.permissionDeniedPermanently = !shouldShowRationale
            controller.errorMessage = context.getString(R.string.voice_permission_denied_hint)
        }
    }

    val controller = remember(context) {
        AskAiVoiceController(
            context = context,
            initialLanguage = initialLang,
            startListeningAction = startListeningImpl,
            stopListeningAction = stopListeningImpl,
            requestPermissionAction = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
        ).also { controllerHolder[0] = it }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                recognizerRef?.cancel()
                recognizerRef?.destroy()
            }
            recognizerRef = null
        }
    }

    return controller
}
