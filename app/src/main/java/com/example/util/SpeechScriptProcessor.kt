package com.example.util

import com.example.model.VoicePreset

enum class ChunkMood {
    NORMAL,
    EXCITED,
    QUESTION,
    SUSPENSE,
}

data class SpeechChunk(
    val text: String,
    val mood: ChunkMood,
    val pauseAfterMs: Int,
    val pitchOffset: Float,
    val rateOffset: Float,
)

object SpeechScriptProcessor {
    private const val MAX_CHUNK_CHARS = 340

    /**
     * Splits long Hindi, English, or Bengali scripts cleanly along natural sentence
     * and paragraph boundaries (supports Devanagari/Bengali danda `।`, `.`, `!`, `?`,
     * ellipsis `...`, and newlines). Computes bounded expressive prosody offsets and
     * natural breathing pause durations so the voice sounds conversational and engaging
     * without ever breaking voice identity.
     */
    fun buildExpressiveChunks(
        rawScript: String,
        preset: VoicePreset,
    ): List<SpeechChunk> {
        val cleaned = normalizeText(rawScript)
        if (cleaned.isEmpty()) return emptyList()

        val paragraphs = cleaned
            .split(Regex("\\n+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val chunks = mutableListOf<SpeechChunk>()

        paragraphs.forEachIndexed { pIndex, paragraph ->
            val sentences = splitIntoSentences(paragraph)
            sentences.forEachIndexed { sIndex, sentence ->
                val isLastInParagraph = sIndex == sentences.lastIndex
                val isVeryLastChunk = pIndex == paragraphs.lastIndex && isLastInParagraph
                val subParts = splitOversizedSentence(sentence, MAX_CHUNK_CHARS)

                subParts.forEachIndexed { partIndex, part ->
                    val trimmed = part.trim()
                    if (trimmed.isEmpty()) return@forEachIndexed
                    val isLastPart = partIndex == subParts.lastIndex
                    val mood = classifyMood(trimmed)
                    val (pitchDelta, rateDelta) = if (preset.usesExpressiveModulation) {
                        prosodyOffsetsFor(mood, preset)
                    } else {
                        0f to 0f
                    }
                    val pauseMs = when {
                        isVeryLastChunk && isLastPart -> 140
                        isLastInParagraph && isLastPart -> 520 // natural paragraph breath
                        !isLastPart -> 150 // mid-sentence comma breath
                        mood == ChunkMood.SUSPENSE -> 460 // dramatic storytelling beat
                        mood == ChunkMood.EXCITED -> 260
                        mood == ChunkMood.QUESTION -> 340
                        else -> 300 // crisp natural sentence transition
                    }
                    chunks.add(
                        SpeechChunk(
                            text = trimmed,
                            mood = mood,
                            pauseAfterMs = pauseMs,
                            pitchOffset = pitchDelta,
                            rateOffset = rateDelta,
                        )
                    )
                }
            }
        }
        return chunks
    }

    private fun normalizeText(input: String): String {
        return input
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace("…", "...")
            .replace(Regex("\\.{4,}"), "...")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private fun splitIntoSentences(paragraph: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0
        while (i < paragraph.length) {
            val ch = paragraph[i]
            current.append(ch)
            val isEndPunct = ch == '।' || ch == '!' || ch == '?' || ch == '.'
            if (isEndPunct) {
                // Keep consecutive punctuation together (e.g., "...", "?!", "!!")
                while (i + 1 < paragraph.length &&
                    (paragraph[i + 1] == '.' || paragraph[i + 1] == '!' ||
                        paragraph[i + 1] == '?' || paragraph[i + 1] == '।')
                ) {
                    i++
                    current.append(paragraph[i])
                }
                val sentence = current.toString().trim()
                if (sentence.isNotEmpty()) {
                    result.add(sentence)
                }
                current.setLength(0)
            }
            i++
        }
        val leftover = current.toString().trim()
        if (leftover.isNotEmpty()) {
            result.add(leftover)
        }
        return result
    }

    private fun splitOversizedSentence(sentence: String, maxChars: Int): List<String> {
        if (sentence.length <= maxChars) return listOf(sentence)
        val clauses = sentence.split(Regex("(?<=[,;—–:])\\s+"))
        val output = mutableListOf<String>()
        val buffer = StringBuilder()
        for (clause in clauses) {
            if (clause.length > maxChars) {
                if (buffer.isNotEmpty()) {
                    output.add(buffer.toString().trim())
                    buffer.setLength(0)
                }
                // Hard wrap by whitespace as last resort
                var wordBuf = StringBuilder()
                for (word in clause.split(Regex("\\s+"))) {
                    if (wordBuf.isNotEmpty() && wordBuf.length + word.length + 1 > maxChars) {
                        output.add(wordBuf.toString().trim())
                        wordBuf = StringBuilder()
                    }
                    if (wordBuf.isNotEmpty()) wordBuf.append(' ')
                    wordBuf.append(word)
                }
                if (wordBuf.isNotEmpty()) output.add(wordBuf.toString().trim())
            } else if (buffer.isNotEmpty() && buffer.length + clause.length + 1 > maxChars) {
                output.add(buffer.toString().trim())
                buffer.setLength(0)
                buffer.append(clause)
            } else {
                if (buffer.isNotEmpty()) buffer.append(' ')
                buffer.append(clause)
            }
        }
        if (buffer.isNotEmpty()) output.add(buffer.toString().trim())
        return output
    }

    private fun classifyMood(text: String): ChunkMood {
        val trimmed = text.trimEnd()
        return when {
            trimmed.endsWith("...") -> ChunkMood.SUSPENSE
            trimmed.endsWith("?") -> ChunkMood.QUESTION
            trimmed.endsWith("!") -> ChunkMood.EXCITED
            else -> ChunkMood.NORMAL
        }
    }

    private fun prosodyOffsetsFor(mood: ChunkMood, preset: VoicePreset): Pair<Float, Float> {
        // Subtle, tightly bounded offsets preserve locked voice identity across every sentence
        return when (preset) {
            VoicePreset.BUNTY_ORIGINAL -> when (mood) {
                ChunkMood.EXCITED -> 0.05f to 0.04f
                ChunkMood.QUESTION -> 0.04f to 0.01f
                ChunkMood.SUSPENSE -> -0.05f to -0.09f
                ChunkMood.NORMAL -> 0f to 0f
            }
            VoicePreset.HORROR -> when (mood) {
                ChunkMood.SUSPENSE -> -0.05f to -0.07f
                ChunkMood.QUESTION -> 0.02f to -0.02f
                ChunkMood.EXCITED -> 0.03f to 0.04f
                ChunkMood.NORMAL -> 0f to 0f
            }
            VoicePreset.FUNNY -> when (mood) {
                ChunkMood.EXCITED -> 0.06f to 0.05f
                ChunkMood.QUESTION -> 0.04f to 0.02f
                ChunkMood.SUSPENSE -> -0.04f to -0.06f
                ChunkMood.NORMAL -> 0f to 0f
            }
            VoicePreset.NORMAL -> 0f to 0f
        }
    }
}
