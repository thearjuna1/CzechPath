package com.czechpath.curriculum;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ExerciseScoringTest {
    @Test
    void czechDiacriticsRemainSignificantByDefault() {
        assertTrue(CurriculumService.normalizeAnswer("Děkuji", false)
                .equals(CurriculumService.normalizeAnswer("děkuji", false)));
        assertFalse(CurriculumService.normalizeAnswer("Děkuji", false)
                .equals(CurriculumService.normalizeAnswer("Dekuji", false)));
    }

    @Test
    void speakingMayExplicitlyIgnoreDiacritics() {
        assertTrue(CurriculumService.normalizeAnswer("Dobrý den", true)
                .equals(CurriculumService.normalizeAnswer("Dobry den", true)));
        assertEquals("dobry den",
                CurriculumService.normalizeAnswer("Dobry den", true));
    }
}
