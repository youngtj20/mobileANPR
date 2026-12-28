package com.platescan.anpr.domain

import java.util.Locale

/**
 * A fixed-length plate layout. [template] uses `L` for a letter slot and `D` for a digit slot.
 * [groups] describes how the canonical characters are grouped for display, and [separators]
 * holds the strings placed between groups.
 */
data class PlateRule(
    val template: String,
    val groups: List<Int>,
    val separators: List<String> = List((groups.size - 1).coerceAtLeast(0)) { " " },
    val name: String = template,
) {
    init {
        require(groups.sum() == template.length) { "groups must cover the whole template" }
    }

    fun format(chars: String): String {
        val out = StringBuilder()
        var cursor = 0
        groups.forEachIndexed { index, size ->
            if (index > 0) out.append(separators.getOrElse(index - 1) { " " })
            out.append(chars, cursor, cursor + size)
            cursor += size
        }
        return out.toString()
    }
}

enum class PlateCountry(
    val code: String,
    val displayName: String,
    val rules: List<PlateRule>,
    val loosePattern: Regex? = null,
    val autoEligible: Boolean = false,
    val autoPriority: Int = 0,
) {
    AUTO(
        code = "AUTO",
        displayName = "Auto detect",
        rules = emptyList(),
    ),

    NIGERIA(
        code = "NG",
        displayName = "Nigeria",
        rules = listOf(
            // ABC 123 DE
            PlateRule("LLLDDDLL", listOf(3, 3, 2), name = "Standard"),
        ),
        loosePattern = Regex("^[A-Z]{2,3}[0-9]{2,3}[A-Z]{2,3}$"),
        autoEligible = true,
        autoPriority = 70,
    ),

    DENMARK(
        code = "DK",
        displayName = "Denmark",
        rules = listOf(
            // CU 22 069
            PlateRule("LLDDDDD", listOf(2, 2, 3), name = "Standard"),
        ),
        loosePattern = Regex("^[A-Z]{2}[0-9]{5}$"),
        autoEligible = true,
        autoPriority = 65,
    ),

    UNITED_KINGDOM(
        code = "UK",
        displayName = "United Kingdom",
        rules = listOf(
            // AB12 CDE
            PlateRule("LLDDLLL", listOf(2, 2, 3), listOf("", " "), name = "Current"),
            // A123 BCD
            PlateRule("LDDDLLL", listOf(1, 3, 3), listOf("", " "), name = "Prefix"),
            // ABC 123D
            PlateRule("LLLDDDL", listOf(3, 3, 1), listOf(" ", ""), name = "Suffix"),
        ),
        loosePattern = Regex("^[A-Z]{2,3}[0-9]{1,4}[A-Z]{0,3}$"),
        autoEligible = true,
        autoPriority = 60,
    ),

    KENYA(
        code = "KE",
        displayName = "Kenya",
        rules = listOf(
            // KDA 123X
            PlateRule("LLLDDDL", listOf(3, 3, 1), listOf(" ", ""), name = "Standard"),
        ),
        loosePattern = Regex("^[A-Z]{3}[0-9]{3}[A-Z]$"),
        autoEligible = true,
        autoPriority = 55,
    ),

    GHANA(
        code = "GH",
        displayName = "Ghana",
        rules = listOf(
            // GT 1234-24
            PlateRule("LLDDDDDD", listOf(2, 4, 2), listOf(" ", "-"), name = "Standard"),
        ),
        loosePattern = Regex("^[A-Z]{2}[0-9]{6}$"),
        autoEligible = true,
        autoPriority = 50,
    ),

    SOUTH_AFRICA(
        code = "ZA",
        displayName = "South Africa",
        rules = listOf(
            // ABC 123 GP
            PlateRule("LLLDDDLL", listOf(3, 3, 2), name = "Provincial"),
            // CA 123456
            PlateRule("LLDDDDDD", listOf(2, 6), name = "National"),
        ),
        loosePattern = Regex("^[A-Z]{2,3}[0-9]{3,6}[A-Z]{0,3}$"),
        autoEligible = true,
        autoPriority = 45,
    ),

    UNITED_STATES(
        code = "US",
        displayName = "United States",
        rules = listOf(
            // ABC 1234
            PlateRule("LLLDDDD", listOf(3, 4), name = "3 letters + 4 digits"),
            // ABC 123
            PlateRule("LLLDDD", listOf(3, 3), name = "3 letters + 3 digits"),
            // ABC 12
            PlateRule("LLLDD", listOf(3, 2), name = "3 letters + 2 digits"),
            // AB 12345
            PlateRule("LLDDDDD", listOf(2, 5), name = "2 letters + 5 digits"),
        ),
        loosePattern = Regex("^[A-Z0-9]{5,8}$"),
        autoEligible = true,
        autoPriority = 20,
    ),

    EUROPE(
        code = "EU",
        displayName = "Europe (generic)",
        rules = emptyList(),
        loosePattern = Regex("^[A-Z]{1,3}[0-9]{1,5}[A-Z]{0,3}$"),
        autoEligible = false,
        autoPriority = 10,
    );

    /** Extra context used only when the user lets the app choose the country automatically. */
    fun autoContextBonus(alnum: String): Int = when (this) {
        KENYA -> if (alnum.startsWith("K")) 18 else 0
        GHANA -> if (alnum.startsWith("G")) 18 else 0
        SOUTH_AFRICA -> when {
            alnum.startsWith("C") && alnum.length == 8 -> 18
            alnum.length == 8 && alnum.takeLast(2) in SA_PROVINCE_CODES -> 24
            else -> 0
        }
        UNITED_KINGDOM -> if (alnum.length == 7 && alnum.take(2).all { it.isLetter() } && alnum[2].isDigit()) 6 else 0
        NIGERIA -> if (alnum.length == 8) 4 else 0
        else -> 0
    }

    companion object {
        private val SA_PROVINCE_CODES = setOf("GP", "WC", "EC", "MP", "LP", "FS", "NW", "NC", "KZ", "ZN")

        val selectable: List<PlateCountry> = listOf(AUTO, NIGERIA)

        fun fromCode(code: String?): PlateCountry =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: AUTO
    }
}

enum class TextSource {
    /** OCR run on a plate-sized crop produced by the localiser. */
    CROP,

    /** OCR run on a whole frame, used as a safety net. */
    FULL_FRAME,

    /** Text typed or corrected by the user. */
    MANUAL,
}

/** One OCR text candidate, e.g. one recognised line. */
data class TextHypothesis(
    val text: String,
    val source: TextSource = TextSource.FULL_FRAME,
)

enum class MatchTier {
    /** Characters already fit the pattern. */
    EXACT,

    /** Characters fit after correcting common OCR confusions such as O/0 or I/1. */
    CORRECTED,

    /** Matched a country's relaxed pattern. */
    LOOSE,

    /** No country pattern matched; an alphanumeric plate-like token was kept. */
    GENERIC,
}

data class PlateMatch(
    val plate: String,
    val normalized: String,
    val country: PlateCountry,
    val confidence: Float,
    val patternMatched: Boolean,
    val tier: MatchTier,
    val edits: Int,
    val rawText: String,
    val ruleName: String? = null,
) {
    /** Short badge shown on result cards. */
    val badge: String
        get() = when {
            !patternMatched && country == PlateCountry.AUTO -> "INTL"
            patternMatched -> country.code
            else -> country.code
        }

    val countryLabel: String
        get() = if (country == PlateCountry.AUTO) "Unclassified" else country.displayName
}

/**
 * Offline plate text parser. Pure Kotlin so it can be unit tested on the JVM.
 *
 * It converts noisy OCR hypotheses into a canonical plate using per-country layout templates,
 * common OCR confusion correction, and a confidence score derived from match quality.
 */
object PlateParser {

    private val LETTER_TO_DIGIT = mapOf(
        'O' to '0', 'Q' to '0', 'D' to '0',
        'I' to '1', 'L' to '1',
        'Z' to '2',
        'S' to '5',
        'G' to '6',
        'T' to '7',
        'B' to '8',
        'A' to '4',
    )

    private val DIGIT_TO_LETTER = mapOf(
        '0' to 'O',
        '1' to 'I',
        '2' to 'Z',
        '4' to 'A',
        '5' to 'S',
        '6' to 'G',
        '7' to 'T',
        '8' to 'B',
    )

    private val CYRILLIC_LOOKALIKES = mapOf(
        'А' to 'A', 'В' to 'B', 'Е' to 'E', 'К' to 'K', 'М' to 'M', 'Н' to 'H',
        'О' to 'O', 'Р' to 'P', 'С' to 'C', 'Т' to 'T', 'У' to 'Y', 'Х' to 'X',
    )

    private val GENERIC_ALLOWED_LENGTH = 5..9

    /** Leading tokens that are country/band labels rather than part of the registration. */
    private val BAND_PREFIXES = setOf("DK", "NG", "UK", "GB", "US", "USA", "GH", "ZA", "KE", "EU", "INTL")

    /** Upper-cases and normalises look-alike characters, preserving separators. */
    fun cleanText(raw: String): String {
        val out = StringBuilder(raw.length)
        raw.trim().forEach { ch ->
            val upper = ch.uppercaseChar()
            val mapped = CYRILLIC_LOOKALIKES[upper] ?: upper
            when {
                mapped in 'A'..'Z' || mapped in '0'..'9' -> out.append(mapped)
                mapped == '-' -> out.append('-')
                mapped.isWhitespace() || mapped == '.' || mapped == '_' || mapped == '/' ||
                    mapped == '–' || mapped == '—' -> out.append(' ')
                // Anything else (borders, punctuation, emoji) is treated as a separator.
                else -> out.append(' ')
            }
        }
        return out.toString().replace(Regex("\\s+"), " ").trim()
    }

    fun tokensOf(raw: String): List<String> =
        cleanText(raw).split(' ', '-').filter { it.isNotEmpty() }

    fun alnumOf(raw: String): String = tokensOf(raw).joinToString("")

    /**
     * Parses OCR hypotheses and returns the best plate match, or null when nothing plate-like
     * could be found. [ocrQuality] (0..1) nudges confidence up or down.
     */
    fun parse(
        hypotheses: List<TextHypothesis>,
        selectedCountry: PlateCountry = PlateCountry.AUTO,
        ocrQuality: Float = 0.8f,
    ): PlateMatch? {
        if (hypotheses.isEmpty()) return null

        val evaluator = Evaluator(selectedCountry, ocrQuality.coerceIn(0f, 1f))
        var best: Scored? = null

        for (hypothesis in hypotheses) {
            // A single OCR line may still contain explicit line breaks; evaluate each piece.
            val pieces = hypothesis.text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            for (piece in pieces) {
                val scored = evaluator.evaluate(piece, hypothesis.source) ?: continue
                if (best == null || scored.isBetterThan(best)) best = scored
            }
        }
        return best?.match
    }

    /**
     * Re-evaluates a plate typed or edited by a human. When recognised, returns the canonical
     * formatting and resolved country; otherwise returns the cleaned upper-case text.
     */
    fun reformat(text: String, selectedCountry: PlateCountry): PlateMatch? {
        val match = parse(listOf(TextHypothesis(text, TextSource.MANUAL)), selectedCountry, 0.85f)
        if (match != null) return match
        val cleaned = cleanText(text)
        if (cleaned.isEmpty()) return null
        return PlateMatch(
            plate = cleaned,
            normalized = alnumOf(cleaned),
            country = selectedCountry,
            confidence = 0.3f,
            patternMatched = false,
            tier = MatchTier.GENERIC,
            edits = 0,
            rawText = text,
        )
    }

    // ---------------------------------------------------------------------------------------

    private data class Prepared(
        val raw: String,
        val tokens: List<String>,
        val alnum: String,
        val noiseChars: Int,
    )

    private data class Scored(val match: PlateMatch, val score: Float) {
        fun isBetterThan(other: Scored): Boolean {
            if (score != other.score) return score > other.score
            val a = match
            val b = other.match
            if (a.edits != b.edits) return a.edits < b.edits
            if (a.country.autoPriority != b.country.autoPriority) {
                return a.country.autoPriority > b.country.autoPriority
            }
            return a.plate.length > b.plate.length
        }
    }

    private class Evaluator(
        private val selected: PlateCountry,
        private val quality: Float,
    ) {
        private val auto = selected == PlateCountry.AUTO
        private val countries: List<PlateCountry> =
            if (auto) PlateCountry.entries.filter { it.autoEligible } else listOf(selected)

        fun evaluate(rawLine: String, source: TextSource): Scored? {
            val prepared = prepare(rawLine) ?: return null

            var specificBest: Scored? = null
            var looseBest: Scored? = null

            for (country in countries) {
                for (rule in country.rules) {
                    val fits = fitRule(prepared, rule, source)
                    for (fit in fits) {
                        val context = if (auto) country.autoContextBonus(fit.normalized) else 0
                        val utility = when (fit.edits) {
                            0 -> 1000f
                            1 -> 900f
                            else -> 800f
                        } - 35f * fit.edits - 18f * fit.noiseChars +
                            0.1f * country.autoPriority + context
                        val tier = if (fit.edits == 0) MatchTier.EXACT else MatchTier.CORRECTED
                        val match = PlateMatch(
                            plate = fit.formatted,
                            normalized = fit.normalized,
                            country = country,
                            confidence = confidence(tier, fit.edits, fit.noiseChars, quality),
                            patternMatched = true,
                            tier = tier,
                            edits = fit.edits,
                            rawText = rawLine,
                            ruleName = rule.name,
                        )
                        val scored = Scored(match, utility)
                        if (specificBest == null || scored.isBetterThan(specificBest)) {
                            specificBest = scored
                        }
                    }
                }

                val looseRegex = country.loosePattern ?: continue
                // Relaxed patterns must never accept plain words ("VOLVO", "SPEED") as plates.
                val hasLettersAndDigits = prepared.alnum.any { it.isLetter() } && prepared.alnum.any { it.isDigit() }
                if (hasLettersAndDigits && looseRegex.matches(prepared.alnum)) {
                    // US' very broad fallback must not steal clear fixed-format reads in auto mode.
                    val utility = if (auto) 400f + 0.1f * country.autoPriority + country.autoContextBonus(prepared.alnum)
                    else 500f
                    val formatted = formatLoose(prepared, country)
                    val match = PlateMatch(
                        plate = formatted,
                        normalized = prepared.alnum,
                        country = country,
                        confidence = confidence(MatchTier.LOOSE, 0, prepared.noiseChars, quality),
                        patternMatched = true,
                        tier = MatchTier.LOOSE,
                        edits = 0,
                        rawText = rawLine,
                        ruleName = "Relaxed pattern",
                    )
                    val scored = Scored(match, utility)
                    if (looseBest == null || scored.isBetterThan(looseBest)) looseBest = scored
                }
            }

            if (specificBest != null) return specificBest
            if (looseBest != null) return looseBest
            return genericCandidate(prepared, rawLine)
        }

        private fun prepare(rawLine: String): Prepared? {
            val tokens = tokensOf(rawLine)
            if (tokens.isEmpty()) return null
            val joined = tokens.joinToString("")
            if (joined.length !in 3..14) return null
            return Prepared(rawLine, tokens, joined, 0)
        }

        private fun genericCandidate(prepared: Prepared, rawLine: String): Scored? {
            // Try the full joined line, then progressively drop badge-like leading/trailing pieces.
            val variants = ArrayList<Prepared>()
            variants += prepared
            if (prepared.tokens.size >= 2) {
                val first = prepared.tokens.first()
                if (first.length <= 3) {
                    val rest = prepared.tokens.drop(1)
                    val alnum = rest.joinToString("")
                    if (alnum.length in GENERIC_ALLOWED_LENGTH) {
                        variants += Prepared(rawLine, rest, alnum, first.length)
                    }
                }
                val last = prepared.tokens.last()
                if (last.length <= 2 && last.all { it.isLetter() }) {
                    val rest = prepared.tokens.dropLast(1)
                    val alnum = rest.joinToString("")
                    if (alnum.length in GENERIC_ALLOWED_LENGTH) {
                        variants += Prepared(rawLine, rest, alnum, last.length)
                    }
                }
            }

            var best: Scored? = null
            for (variant in variants) {
                if (variant.alnum.length !in GENERIC_ALLOWED_LENGTH) continue
                if (!variant.alnum.any { it.isLetter() } || !variant.alnum.any { it.isDigit() }) continue
                // Reject long runs of a single glyph or obvious OCR junk such as "AAAAAA".
                if (variant.alnum.toSet().size < 3) continue

                val formatted = formatLoose(variant, selected)
                val match = PlateMatch(
                    plate = formatted,
                    normalized = variant.alnum,
                    country = selected,
                    confidence = confidence(MatchTier.GENERIC, 0, variant.noiseChars, quality),
                    patternMatched = false,
                    tier = MatchTier.GENERIC,
                    edits = 0,
                    rawText = rawLine,
                )
                val utility = 200f + variant.alnum.length - 15f * variant.noiseChars
                val scored = Scored(match, utility)
                if (best == null || scored.isBetterThan(best)) best = scored
            }
            return best
        }

        private data class Fit(
            val formatted: String,
            val normalized: String,
            val edits: Int,
            val noiseChars: Int,
        )

        private fun fitRule(prepared: Prepared, rule: PlateRule, source: TextSource): List<Fit> {
            val results = ArrayList<Fit>()
            val alnum = prepared.alnum
            val templateLen = rule.template.length
            val maxEdits = if (templateLen >= 7) 2 else 1

            fun attempt(chars: String, noiseChars: Int) {
                if (chars.length != templateLen) return
                val fit = fitTemplate(chars, rule.template) ?: return
                if (fit.second > maxEdits) return
                results += Fit(rule.format(fit.first), fit.first, fit.second, noiseChars)
            }

            if (alnum.length == templateLen) {
                attempt(alnum, prepared.noiseChars)
            }

            // A country band ("DK", "NG", "UK", ...) is sometimes read as a separate leading
            // token, e.g. "DK CU 22 069". Try the characters after it before trimming edges.
            if (prepared.tokens.size >= 2) {
                val first = prepared.tokens.first()
                if (first in BAND_PREFIXES) {
                    val restAlnum = prepared.tokens.drop(1).joinToString("")
                    if (restAlnum.length == templateLen) {
                        attempt(restAlnum, prepared.noiseChars + first.length)
                    }
                }
            }

            // OCR crops sometimes include a stray border glyph, or a merged country band. Try
            // trimming a couple of characters from the edges before giving up on a template.
            val allowTrim = source == TextSource.CROP || source == TextSource.MANUAL
            if (allowTrim && alnum.length > templateLen) {
                val diff = alnum.length - templateLen
                val maxTrim = if (auto) 1 else 2
                if (diff in 1..maxTrim) {
                    for (startDrop in 0..diff) {
                        val endDrop = diff - startDrop
                        val end = alnum.length - endDrop
                        if (end <= startDrop) continue
                        attempt(alnum.substring(startDrop, end), prepared.noiseChars + diff)
                    }
                }
            }
            return results
        }

        /** Returns fitted characters plus the number of OCR confusion corrections applied. */
        private fun fitTemplate(chars: String, template: String): Pair<String, Int>? {
            val out = StringBuilder(template.length)
            var edits = 0
            for (i in template.indices) {
                val ch = chars[i]
                when (template[i]) {
                    'L' -> when {
                        ch in 'A'..'Z' -> out.append(ch)
                        else -> {
                            val mapped = DIGIT_TO_LETTER[ch] ?: return null
                            edits++
                            out.append(mapped)
                        }
                    }
                    'D' -> when {
                        ch in '0'..'9' -> out.append(ch)
                        else -> {
                            val mapped = LETTER_TO_DIGIT[ch] ?: return null
                            edits++
                            out.append(mapped)
                        }
                    }
                    else -> return null
                }
            }
            return out.toString() to edits
        }

        private fun formatLoose(prepared: Prepared, country: PlateCountry): String {
            // Keep the OCR grouping when it is sensible, otherwise show compact characters.
            val tokens = prepared.tokens.filter { it.isNotEmpty() }
            val tokensClean = tokens.all { token -> token.all { it.isLetterOrDigit() } }
            if (tokensClean && tokens.size in 2..4 && tokens.sumOf { it.length } == prepared.alnum.length) {
                if (country == PlateCountry.GHANA && prepared.alnum.length == 8 && tokens.size == 3) {
                    return "${tokens[0]} ${tokens[1]}-${tokens[2]}"
                }
                return tokens.joinToString(" ")
            }
            // Split merged text into a 3 + rest pattern only when that matches how it reads.
            return prepared.alnum
        }

        private fun confidence(tier: MatchTier, edits: Int, noiseChars: Int, quality: Float): Float {
            val base = when (tier) {
                MatchTier.EXACT -> 0.97f - 0.018f * noiseChars
                MatchTier.CORRECTED -> (0.92f - 0.055f * edits) - 0.018f * noiseChars
                MatchTier.LOOSE -> 0.68f - 0.018f * noiseChars
                MatchTier.GENERIC -> 0.42f - 0.018f * noiseChars
            }
            val blended = base * 0.86f + quality.coerceIn(0f, 1f) * 0.14f
            return blended.coerceIn(0.05f, 0.99f)
        }
    }
}
