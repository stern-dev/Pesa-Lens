package com.example.domain.ai

import android.content.Context

object VoiceInputPreferences {
    private const val PREFS_NAME = "pesalens_voice_prefs"
    private const val KEY_SPEECH_LANGUAGE = "speech_language"

    fun getSpeechLanguage(context: Context): VoiceSpeechLanguage {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return VoiceSpeechLanguage.fromStored(prefs.getString(KEY_SPEECH_LANGUAGE, null))
    }

    fun setSpeechLanguage(context: Context, language: VoiceSpeechLanguage) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_SPEECH_LANGUAGE, language.name).apply()
    }
}
