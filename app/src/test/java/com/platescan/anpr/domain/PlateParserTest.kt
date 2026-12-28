package com.platescan.anpr.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlateParserTest {

    private fun parse(
        text: String,
        country: PlateCountry = PlateCountry.AUTO,
        source: TextSource = TextSource.CROP,
    ): PlateMatch? = PlateParser.parse(listOf(TextHypothesis(text, source)), country)

    @Test
    fun danishPlate_fromSample_isFormattedAndDetected() {
        val match = parse("CU22069")
        assertNotNull(match)
        assertEquals("CU 22 069", match!!.plate)
        assertEquals(PlateCountry.DENMARK, match.country)
        assertEquals(MatchTier.EXACT, match.tier)
        assertTrue(match.patternMatched)
        assertEquals("DK", match.badge)
        assertTrue("exact match should be high confidence", match.confidence > 0.9f)
    }

    @Test
    fun danishPlate_ignoresCountryBandPrefix() {
        val match = parse("DK CU 22 069")
        assertNotNull(match)
        assertEquals("CU 22 069", match!!.plate)
        assertEquals(PlateCountry.DENMARK, match.country)
        assertTrue(match.confidence > 0.9f)
    }

    @Test
    fun danishPlate_correctsLetterOToZero() {
        val match = parse("CU 22 O69")
        assertNotNull(match)
        assertEquals("CU 22 069", match!!.plate)
        assertEquals(PlateCountry.DENMARK, match.country)
        assertEquals(MatchTier.CORRECTED, match.tier)
        assertEquals(1, match.edits)
        assertTrue(match.confidence > 0.8f)
    }

    @Test
    fun ukPlate_currentFormat() {
        val match = parse("AB12 CDE")
        assertNotNull(match)
        assertEquals("AB12 CDE", match!!.plate)
        assertEquals(PlateCountry.UNITED_KINGDOM, match.country)
        assertEquals(MatchTier.EXACT, match.tier)
    }

    @Test
    fun ukPlate_correctsDigitToLetterConfusion() {
        // "5" in a letter slot is read as "S" (the reverse O -> 0 direction is covered by the
        // Danish test above).
        val match = parse("AB12 CD5", PlateCountry.UNITED_KINGDOM)
        assertNotNull(match)
        assertEquals("AB12 CDS", match!!.plate)
        assertEquals(MatchTier.CORRECTED, match.tier)
        assertEquals(1, match.edits)
    }

    @Test
    fun ukPlate_prefixFormatIsKeptWhenItFitsExactly() {
        // A812 CDE is already a valid prefix-format registration, so no character correction is
        // applied even though correcting 8 -> B would also produce a current-format plate.
        val match = parse("A812 CDE", PlateCountry.UNITED_KINGDOM)
        assertNotNull(match)
        assertEquals("A812 CDE", match!!.plate)
        assertEquals(MatchTier.EXACT, match.tier)
        assertEquals(0, match.edits)
    }

    @Test
    fun ukSuffixAndKenya_areDisambiguatedByFirstLetter() {
        val kenya = parse("KDA 123X")
        assertNotNull(kenya)
        assertEquals(PlateCountry.KENYA, kenya!!.country)
        assertEquals("KDA 123X", kenya.plate)

        val uk = parse("ABC 123D")
        assertNotNull(uk)
        assertEquals(PlateCountry.UNITED_KINGDOM, uk!!.country)
        assertEquals("ABC 123D", uk.plate)
    }

    @Test
    fun nigeriaPlate_formatsWithSpaces() {
        val match = parse("ABC123DE")
        assertNotNull(match)
        assertEquals("ABC 123 DE", match!!.plate)
        assertEquals(PlateCountry.NIGERIA, match.country)
        assertEquals(MatchTier.EXACT, match.tier)
    }

    @Test
    fun southAfrica_provinceSuffixWinsOverNigeriaTemplate() {
        val match = parse("ABC 123 GP")
        assertNotNull(match)
        assertEquals(PlateCountry.SOUTH_AFRICA, match!!.country)
        assertEquals("ABC 123 GP", match.plate)

        val national = parse("CA 123456")
        assertNotNull(national)
        assertEquals(PlateCountry.SOUTH_AFRICA, national!!.country)
        assertEquals("CA 123456", national.plate)
    }

    @Test
    fun ghanaPlate_keepsHyphenBeforeYear() {
        val match = parse("GT 1234-24")
        assertNotNull(match)
        assertEquals(PlateCountry.GHANA, match!!.country)
        assertEquals("GT 1234-24", match.plate)
    }

    @Test
    fun unitedStates_basicFormats() {
        val match = parse("ABC 1234")
        assertNotNull(match)
        assertEquals(PlateCountry.UNITED_STATES, match!!.country)
        assertEquals("ABC 1234", match.plate)

        val short = parse("XYZ 987", PlateCountry.UNITED_STATES)
        assertNotNull(short)
        assertEquals("XYZ 987", short!!.plate)
    }

    @Test
    fun selectedCountry_restrictsAutoDetection() {
        val match = parse("CU 22 069", PlateCountry.NIGERIA)
        // Denmark's pattern is not a Nigerian pattern, so Nigeria keeps it as a generic read.
        assertNotNull(match)
        assertFalse(match!!.patternMatched)
        assertEquals(PlateCountry.NIGERIA, match.country)
        assertEquals(MatchTier.GENERIC, match.tier)
        assertTrue(match.confidence < 0.6f)
    }

    @Test
    fun selectedCountry_toleratesOneStrayCropGlyph() {
        val match = parse("1CU22069", PlateCountry.DENMARK, TextSource.CROP)
        assertNotNull(match)
        assertEquals("CU 22 069", match!!.plate)
        assertEquals(MatchTier.EXACT, match.tier)
        assertTrue(match.confidence > 0.85f)
    }

    @Test
    fun textHypotheses_picksBestLineAmongNoise() {
        val hypotheses = listOf(
            TextHypothesis("SPEED LIMIT 50", TextSource.FULL_FRAME),
            TextHypothesis("CU 22 069", TextSource.CROP),
            TextHypothesis("2026", TextSource.FULL_FRAME),
        )
        val match = PlateParser.parse(hypotheses)
        assertNotNull(match)
        assertEquals("CU 22 069", match!!.plate)
        assertEquals(PlateCountry.DENMARK, match.country)
    }

    @Test
    fun emptyOrNonPlateText_returnsNull() {
        assertNull(parse(""))
        assertNull(parse("   "))
        assertNull(parse("VOLVO"))
        assertNull(parse("2026"))
        assertNull(parse("SPEED LIMIT"))
    }

    @Test
    fun reformat_manualEntryCanonicalises() {
        val match = PlateParser.reformat("cu22069", PlateCountry.AUTO)
        assertNotNull(match)
        assertEquals("CU 22 069", match!!.plate)
        assertEquals(PlateCountry.DENMARK, match.country)

        val generic = PlateParser.reformat("my custom 42", PlateCountry.EUROPE)
        assertNotNull(generic)
        assertTrue(generic!!.plate.isNotEmpty())
    }

    @Test
    fun cleanText_normalisesLookalikesAndSeparators() {
        assertEquals("AB12 CDE", PlateParser.cleanText(" аb12–cde "))
        assertEquals("AB 12 CD", PlateParser.cleanText("AB.12/CD"))
        assertEquals(listOf("GT", "1234", "24"), PlateParser.tokensOf("GT 1234-24"))
    }

    @Test
    fun templateFitter_rejectsTooManyCorrections() {
        // "8" -> B, "1" -> I and "Z" -> 2 would need three corrections for the Danish template.
        val match = parse("81Z3456", PlateCountry.DENMARK)
        assertNotNull(match)
        // Three edits exceed the per-template limit, so a generic read is kept instead.
        assertEquals(MatchTier.GENERIC, match!!.tier)
        assertFalse(match.patternMatched)
    }

    @Test
    fun twoEdits_areStillAcceptedForLongTemplates() {
        val match = parse("8123456", PlateCountry.DENMARK)
        assertNotNull(match)
        assertEquals("BI 23 456", match!!.plate)
        assertEquals(MatchTier.CORRECTED, match.tier)
        assertEquals(2, match.edits)
    }
}
