package com.example.util

import com.example.model.SpeechLanguage

object LanguageDetector {
    /**
     * Detects Hindi (Devanagari), Bengali (Bangla script), or English (Latin)
     * automatically from user input text. Returns null when text contains no
     * recognizable letters so the caller preserves the user's current selection.
     */
    fun detectLanguage(text: String): SpeechLanguage? {
        var devanagariCount = 0
        var bengaliCount = 0
        var latinCount = 0

        for (ch in text) {
            when (ch.code) {
                in 0x0900..0x097F -> devanagariCount++
                in 0x0980..0x09FF -> bengaliCount++
                in 0x0041..0x005A, in 0x0061..0x007A -> latinCount++
            }
        }

        if (devanagariCount == 0 && bengaliCount == 0 && latinCount == 0) {
            return null
        }

        return when {
            bengaliCount >= devanagariCount && bengaliCount >= latinCount -> SpeechLanguage.BENGALI
            devanagariCount >= bengaliCount && devanagariCount >= latinCount -> SpeechLanguage.HINDI
            else -> SpeechLanguage.ENGLISH
        }
    }
}
