package com.example.util

import android.content.Context
import com.example.model.SpeechLanguage
import com.example.model.VoicePreset

/**
 * Persists the exact selected Android TTS voice name per (VoicePreset, SpeechLanguage)
 * so Bunty Original Hindi Voice (and every other style) keeps a consistent, locked
 * voice identity across generations and app restarts.
 */
class VoiceIdentityStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getLockedVoiceName(preset: VoicePreset, language: SpeechLanguage): String? {
        return prefs.getString(key(preset, language), null)?.takeIf { it.isNotBlank() }
    }

    fun lockVoiceName(preset: VoicePreset, language: SpeechLanguage, voiceName: String) {
        prefs.edit().putString(key(preset, language), voiceName).apply()
    }

    fun clearLockedVoice(preset: VoicePreset, language: SpeechLanguage) {
        prefs.edit().remove(key(preset, language)).apply()
    }

    private fun key(preset: VoicePreset, language: SpeechLanguage): String =
        "locked_voice_${preset.id}_${language.code}"

    companion object {
        private const val PREFS_NAME = "bunty_voice_identity_prefs"
    }
}
