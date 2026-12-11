package com.example.domain.ai

enum class VoiceSpeechLanguage(
    val shortLabel: String,
    val displayName: String,
    val bcp47Tag: String
) {
    ENGLISH("EN", "English", "en-KE"),
    KISWAHILI("SW", "Kiswahili", "sw-KE");

    companion object {
        fun fromStored(raw: String?): VoiceSpeechLanguage =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: ENGLISH
    }
}

object VoiceDraftMerger {

    /**
     * Merges a typed draft prefix captured before dictation began with live or final
     * speech-to-text transcripts so the user can review and edit before sending.
     */
    fun mergeDraftWithTranscript(existingPrefix: String, incomingTranscript: String): String {
        val cleanTranscript = incomingTranscript.trim()
        if (cleanTranscript.isEmpty()) return existingPrefix
        val cleanPrefix = existingPrefix.trimEnd()
        if (cleanPrefix.isEmpty()) return cleanTranscript
        return "$cleanPrefix $cleanTranscript"
    }

    /**
     * Normalizes Android SpeechRecognizer RMS dB levels (typically -2f..10f) to 0f..1f.
     */
    fun normalizeRmsDb(rmsDb: Float): Float {
        if (!rmsDb.isFinite()) return 0f
        return ((rmsDb + 2f) / 12f).coerceIn(0f, 1f)
    }

    /**
     * Maps Android SpeechRecognizer error codes to plain-language guidance without
     * requiring Android framework classes at JVM unit-test time.
     */
    fun mapSpeechErrorMessage(
        errorCode: Int,
        language: VoiceSpeechLanguage
    ): String = when (errorCode) {
        1, 2 -> "Network issue during speech recognition. Check connection or type below."
        3 -> "Microphone audio error. Try tapping the mic again."
        4 -> "Speech service temporarily unavailable. Try again in a moment."
        6 -> "No speech detected. Tap the mic and speak clearly."
        7 -> "Couldn't catch that clearly. Try speaking again or switch EN/SW."
        8 -> "Voice recognizer is busy. Wait a moment and tap the mic again."
        9 -> "Microphone permission is required for voice input."
        12, 13 -> "${language.displayName} speech pack isn't available offline on this device. Check Google Voice settings or switch language."
        else -> "Voice dictation couldn't complete. Try again or type below."
    }
}
