package com.parkingcarfinder.app.data

import java.text.Normalizer
import java.util.Locale

data class ParkingTextCandidate(
    val text: String,
    val score: Int,
)

/**
 * Turns raw OCR text into a short list of parking-label candidates. OCR may see
 * floor signs, zone names and advertising in the same frame, so ranking is kept
 * deterministic and the UI asks the user to confirm the value before filling it in.
 */
object ParkingTextParser {
    private val letterNumberPattern =
        Regex("""(?<![A-Z0-9])([A-Z]{1,3})\s*(-?)\s*([0-9]{1,5})(?![A-Z0-9])""")
    private val zoneNumberPattern =
        Regex("""([A-Z\u4E00-\u9FFF]{1,3}\s*区)\s*(-?)\s*([0-9]{1,5})""")
    private val numberOnlyPattern =
        Regex("""(?<![A-Z0-9])([0-9]{2,5})(?![A-Z0-9])""")
    private val mixedCodePattern =
        Regex("""(?<![A-Z0-9])([A-Z0-9]{4,10})(?![A-Z0-9])""")

    fun candidates(rawText: String, limit: Int = 3): List<ParkingTextCandidate> {
        if (rawText.isBlank() || limit <= 0) return emptyList()
        val normalized = normalize(rawText)
        val scored = linkedMapOf<String, Int>()

        fun offer(text: String, score: Int) {
            val cleaned = text.filterNot { it.isWhitespace() }.trim('-', '·', '.', '_')
            if (cleaned.length !in 2..10) return
            scored[cleaned] = maxOf(score, scored[cleaned] ?: Int.MIN_VALUE)
        }

        zoneNumberPattern.findAll(normalized).forEach { match ->
            val area = match.groupValues[1].replace(" ", "")
            val separator = match.groupValues[2].ifBlank { "" }
            val number = match.groupValues[3]
            val score = 126 + (if (separator.isNotEmpty()) 18 else 0) + number.length * 3
            offer(area + separator + number, score)
        }
        letterNumberPattern.findAll(normalized).forEach { match ->
            val prefix = match.groupValues[1]
            val separator = match.groupValues[2]
            val number = match.groupValues[3]
            // Prefer labels with an explicit separator and a longer numeric part.
            val score = 110 + (if (separator.isNotEmpty()) 28 else 0) + number.length * 4 - prefix.length
            offer(prefix + separator + number, score)
        }
        mixedCodePattern.findAll(normalized).forEach { match ->
            val code = match.groupValues[1]
            if (code.any { it.isLetter() } && code.any { it.isDigit() }) {
                // Ground bay codes often alternate letters and digits, e.g. B5J002.
                offer(code, 152 + code.length * 4)
            }
        }
        numberOnlyPattern.findAll(normalized).forEach { match ->
            val number = match.groupValues[1]
            // A bare number is useful as a fallback, but weaker than C-128 or C区128.
            offer(number, 55 + number.length * 3)
        }

        return scored.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(limit)
            .map { ParkingTextCandidate(text = it.key, score = it.value) }
    }

    fun normalize(rawText: String): String =
        Normalizer.normalize(rawText, Normalizer.Form.NFKC)
            .uppercase(Locale.ROOT)
            .replace('—', '-')
            .replace('–', '-')
            .replace('−', '-')
            .replace('﹣', '-')
            .replace('－', '-')
            .replace('＿', '-')
            .replace('·', '-')
}
