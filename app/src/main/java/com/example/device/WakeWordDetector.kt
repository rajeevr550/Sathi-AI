package com.example.device

import java.util.Locale

data class WakeDetection(
    val detected: Boolean,
    val trailingCommand: String
)

/**
 * Detects "Hey Saathi" / "OK Saathi" wake phrases in English, Hinglish, and Devanagari.
 * If the user speaks a full command right after the wake phrase (e.g., "Hey Saathi torch on"),
 * the trailing command is returned for immediate execution without requiring a second turn.
 */
object WakeWordDetector {

    private val WAKE_PREFIXES = listOf(
        "hey saathi",
        "hey sathi",
        "ok saathi",
        "ok sathi",
        "okay saathi",
        "okay sathi",
        "hi saathi",
        "hi sathi",
        "hello saathi",
        "hello sathi",
        "sun saathi",
        "sun sathi",
        "suno saathi",
        "suno sathi",
        "aye saathi",
        "ay saathi",
        "saathi ai",
        "sathi ai",
        "हे साथी",
        "ओके साथी",
        "हाय साथी",
        "सुनो साथी",
        "सुन साथी",
        "साथी एआई",
        "saathi",
        "sathi",
        "साथी"
    )

    fun detect(rawText: String): WakeDetection {
        val cleaned = rawText.trim()
        if (cleaned.isEmpty()) return WakeDetection(false, "")
        val lower = cleaned.lowercase(Locale.ROOT)
            .replace(Regex("[,!.:;]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        for (prefix in WAKE_PREFIXES) {
            if (lower == prefix) {
                return WakeDetection(detected = true, trailingCommand = "")
            }
            if (lower.startsWith("$prefix ")) {
                val remainder = lower.removePrefix("$prefix ").trim()
                return WakeDetection(detected = true, trailingCommand = remainder)
            }
            val idx = lower.indexOf(" $prefix ")
            if (idx >= 0) {
                val remainder = lower.substring(idx + prefix.length + 2).trim()
                return WakeDetection(detected = true, trailingCommand = remainder)
            }
        }
        return WakeDetection(false, "")
    }
}
