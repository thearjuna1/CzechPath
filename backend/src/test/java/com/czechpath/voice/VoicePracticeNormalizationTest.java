package com.czechpath.voice;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class VoicePracticeNormalizationTest {
    @Test
    void normalizesCaseWhitespaceAndFinalPunctuationButPreservesCzechDiacritics() {
        assertEquals(VoicePracticeService.normalize("DĚKUJI!"),
                VoicePracticeService.normalize("děkuji"));
        assertEquals(VoicePracticeService.normalize("Dobrý   den."),
                VoicePracticeService.normalize("dobrý den"));
        org.junit.jupiter.api.Assertions.assertNotEquals(
                VoicePracticeService.normalize("Děkuji"),
                VoicePracticeService.normalize("Dekuji"));
    }
}
