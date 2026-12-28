package com.example.model

import java.util.Locale

enum class SpeechLanguage(
    val code: String,
    val displayName: String,
    val buttonLabel: String,
    val shortLabel: String,
    val locale: Locale,
) {
    HINDI(
        code = "hi-IN",
        displayName = "हिंदी (Hindi)",
        buttonLabel = "HINDI",
        shortLabel = "HI",
        locale = Locale.forLanguageTag("hi-IN"),
    ),
    ENGLISH(
        code = "en-IN",
        displayName = "English",
        buttonLabel = "ENGLISH",
        shortLabel = "EN",
        locale = Locale.forLanguageTag("en-IN"),
    ),
    BENGALI(
        code = "bn-IN",
        displayName = "বাংলা (Bengali)",
        buttonLabel = "BENGALI",
        shortLabel = "BN",
        locale = Locale.forLanguageTag("bn-IN"),
    ),
}

enum class VoiceGenderPreference {
    FEMALE,
    MALE,
}

enum class VoicePreset(
    val id: String,
    val title: String,
    val buttonLabel: String,
    val subtitle: String,
    val defaultPitch: Float,
    val defaultRate: Float,
    val genderPreference: VoiceGenderPreference,
    val badgeText: String,
    val usesExpressiveModulation: Boolean = false,
) {
    BUNTY_ORIGINAL(
        id = "bunty_original",
        title = "Bunty Original Hindi Voice",
        buttonLabel = "BUNTY ORIGINAL",
        subtitle = "Natural Indian male • Expressive storytelling",
        defaultPitch = 1.07f,
        defaultRate = 1.03f,
        genderPreference = VoiceGenderPreference.MALE,
        badgeText = "SIGNATURE",
        usesExpressiveModulation = true,
    ),
    HORROR(
        id = "horror",
        title = "Bunty Horror Voice",
        buttonLabel = "HORROR FEMALE",
        subtitle = "Deep, mysterious & scary storytelling",
        defaultPitch = 0.78f,
        defaultRate = 0.80f,
        genderPreference = VoiceGenderPreference.FEMALE,
        badgeText = "SUSPENSE",
        usesExpressiveModulation = true,
    ),
    FUNNY(
        id = "funny",
        title = "Bunty Funny Voice",
        buttonLabel = "FUNNY MALE",
        subtitle = "Playful, energetic cartoon comedy style",
        defaultPitch = 1.28f,
        defaultRate = 1.12f,
        genderPreference = VoiceGenderPreference.MALE,
        badgeText = "CARTOON",
        usesExpressiveModulation = true,
    ),
    NORMAL(
        id = "normal",
        title = "Bunty Normal Voice",
        buttonLabel = "NORMAL MALE",
        subtitle = "Friendly, clear narration for videos",
        defaultPitch = 0.98f,
        defaultRate = 1.00f,
        genderPreference = VoiceGenderPreference.MALE,
        badgeText = "NATURAL",
        usesExpressiveModulation = false,
    );

    fun previewScript(language: SpeechLanguage): String = when (this) {
        BUNTY_ORIGINAL -> when (language) {
            SpeechLanguage.HINDI -> "नमस्ते दोस्तों! मैं हूँ बंटी! आज की इस दमदार कहानी में कुछ ऐसा होने वाला है... जिसे सुनकर आप चौंक जाएँगे! क्या आप तैयार हैं? तो चलिए, शुरू करते हैं!"
            SpeechLanguage.ENGLISH -> "Hey friends! I am Bunty! Today's story takes a wild turn... you won't believe what happens next! Ready for the adventure? Let's jump right in!"
            SpeechLanguage.BENGALI -> "নমস্কার বন্ধুরা! আমি বন্টি! আজকের এই দারুণ গল্পে এমন কিছু ঘটতে চলেছে... যা শুনে সবাই অবাক হয়ে যাবে! তোমরা তৈরি তো? তাহলে চলো শুরু করি!"
        }
        HORROR -> when (language) {
            SpeechLanguage.HINDI -> "अँधेरी रात थी... और उस पुराने कमरे के बाहर किसी के क़दमों की आवाज़ आई।"
            SpeechLanguage.ENGLISH -> "It was a dark, silent night... and footsteps slowly stopped right outside the door."
            SpeechLanguage.BENGALI -> "রাতটা ছিল ভীষণ অন্ধকার... আর হঠাৎ পুরোনো দরজার বাইরে কারো পায়ের শব্দ শোনা গেল।"
        }
        FUNNY -> when (language) {
            SpeechLanguage.HINDI -> "अरे यार! मैं हूँ बंटी! आज हम मिलकर ऐसा धमाकेदार कॉमेडी वीडियो बनाएंगे कि सब हँसते रह जाएँगे!"
            SpeechLanguage.ENGLISH -> "Hey buddies! I'm Bunty! Let's make a super funny cartoon video that cracks everyone up!"
            SpeechLanguage.BENGALI -> "আরে বন্ধুরা! আমি বন্টি! আজ আমরা দারুণ মজার একটি কার্টুন ভিডিও তৈরি করব, চলো শুরু করি!"
        }
        NORMAL -> when (language) {
            SpeechLanguage.HINDI -> "नमस्ते दोस्तों, बंटी एआई वॉइस में आपका स्वागत है। आज हम एक नई कहानी सुनेंगे।"
            SpeechLanguage.ENGLISH -> "Hello friends, welcome to Bunty AI Voice. Today we are creating a clear, natural video narration."
            SpeechLanguage.BENGALI -> "নমস্কার বন্ধুরা, বন্টি এআই ভয়েসে স্বাগতম। আজ আমরা একটি সুন্দর ভিডিও ভয়েস তৈরি করব।"
        }
    }
}

enum class AudioExportFormat(
    val extension: String,
    val mimeType: String,
    val label: String,
    val badge: String,
) {
    MP3(
        extension = "mp3",
        mimeType = "audio/mpeg",
        label = "MP3",
        badge = "Real MPEG-3 • Universal",
    ),
    WAV(
        extension = "wav",
        mimeType = "audio/wav",
        label = "WAV",
        badge = "Lossless PCM",
    ),
}

data class EngineVoiceInfo(
    val name: String,
    val displayLabel: String,
    val localeTag: String,
    val isOffline: Boolean,
    val qualityScore: Int,
)

data class GeneratedAudio(
    val filePath: String,
    val fileName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val sampleRate: Int,
    val language: SpeechLanguage,
    val preset: VoicePreset,
    val lockedVoiceLabel: String,
    val chunkCount: Int,
    val waveformPeaks: List<Float>,
    val previewText: String,
)

data class SavedExport(
    val fileName: String,
    val displayLocation: String,
    val uriString: String,
    val sizeBytes: Long,
    val formatLabel: String,
    val format: AudioExportFormat,
)

data class SelectedAudioFile(
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String,
)
