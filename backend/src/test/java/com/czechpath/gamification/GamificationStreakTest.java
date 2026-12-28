package com.czechpath.gamification;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class GamificationStreakTest {
    @Test
    void xpLevelsUseOneHundredXpPerLevel() {
        assertEquals(1, GamificationService.calculateLevel(99));
        assertEquals(2, GamificationService.calculateLevel(100));
        assertEquals(3, GamificationService.calculateLevel(250));
    }
    @Test
    void duplicateActivityDoesNotIncreaseStreak() {
        LocalDate today = LocalDate.of(2026, 12, 28);
        assertEquals(4, GamificationService.calculateStreak(today, today, 4));
    }

    @Test
    void consecutiveDayIncreasesStreak() {
        LocalDate yesterday = LocalDate.of(2026, 12, 27);
        LocalDate today = LocalDate.of(2026, 12, 28);
        assertEquals(5, GamificationService.calculateStreak(yesterday, today, 4));
    }

    @Test
    void missedDayRestartsStreak() {
        LocalDate old = LocalDate.of(2026, 12, 25);
        LocalDate today = LocalDate.of(2026, 12, 28);
        assertEquals(1, GamificationService.calculateStreak(old, today, 12));
    }
}
