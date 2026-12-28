package com.czechpath.curriculum;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.czechpath.gamification.GamificationService;
import java.util.List;
import org.junit.jupiter.api.Test;

class AnswerSafetyTest {
    @Test
    void sentenceTilesAreNeverSentInTheStoredAnswerOrder() {
        List<String> answer = List.of("Dobrý", "den");
        assertNotEquals(answer, CurriculumService.scrambled(answer));
        assertNotEquals(List.of("a", "b", "c"), CurriculumService.scrambled(List.of("a", "b", "c")));
    }

    @Test
    void accuracyIsCorrectAttemptsOverAllAttempts() {
        assertEquals(0, GamificationService.calculateAccuracy(0, 0));
        assertEquals(50, GamificationService.calculateAccuracy(2, 4));
        assertEquals(100, GamificationService.calculateAccuracy(3, 3));
        assertEquals(33, GamificationService.calculateAccuracy(1, 3));
    }
}
