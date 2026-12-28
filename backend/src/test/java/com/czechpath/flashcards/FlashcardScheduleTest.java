package com.czechpath.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class FlashcardScheduleTest {
    private final LocalDateTime reviewedAt = LocalDateTime.parse("2026-12-28T10:00:00");

    @Test
    void followsSm2IntervalsForConsecutiveSuccessfulReviews() {
        FlashcardService.Schedule first = FlashcardService.schedule(
                0, 0, new BigDecimal("2.50"), 5, reviewedAt);
        assertEquals(1, first.repetitions());
        assertEquals(1, first.intervalDays());
        assertEquals(new BigDecimal("2.60"), first.easeFactor());

        FlashcardService.Schedule second = FlashcardService.schedule(
                first.repetitions(), first.intervalDays(), first.easeFactor(), 4, reviewedAt);
        assertEquals(2, second.repetitions());
        assertEquals(6, second.intervalDays());
        assertEquals(new BigDecimal("2.60"), second.easeFactor());

        FlashcardService.Schedule third = FlashcardService.schedule(
                second.repetitions(), second.intervalDays(), second.easeFactor(), 5, reviewedAt);
        assertEquals(3, third.repetitions());
        assertEquals(16, third.intervalDays());
        assertEquals(new BigDecimal("2.70"), third.easeFactor());
    }

    @Test
    void failedRecallResetsRepetitionsAndKeepsMinimumEaseFactor() {
        FlashcardService.Schedule failed = FlashcardService.schedule(
                4, 30, new BigDecimal("2.50"), 2, reviewedAt);
        assertEquals(0, failed.repetitions());
        assertEquals(1, failed.intervalDays());
        assertEquals(new BigDecimal("2.18"), failed.easeFactor());

        FlashcardService.Schedule minimum = FlashcardService.schedule(
                2, 6, new BigDecimal("1.30"), 0, reviewedAt);
        assertEquals(new BigDecimal("1.30"), minimum.easeFactor());
    }

    @Test
    void rejectsInvalidReviewQualityOrPriorState() {
        assertThrows(IllegalArgumentException.class, () -> FlashcardService.schedule(
                0, 0, new BigDecimal("2.50"), 6, reviewedAt));
        assertThrows(IllegalArgumentException.class, () -> FlashcardService.schedule(
                -1, 0, new BigDecimal("2.50"), 5, reviewedAt));
    }
}
