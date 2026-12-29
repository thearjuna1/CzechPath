package com.czechpath.flashcards;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public final class FlashcardDtos {
    private FlashcardDtos() {
    }

    public record Flashcard(
            long vocabularyId,
            String czechText,
            String pronunciation,
            String czechExample,
            String teachingText,
            String secondaryText,
            String lessonTitle,
            int repetitions,
            int intervalDays,
            double easeFactor,
            String dueAt) {
    }

    public record ReviewRequest(
            @NotNull UUID requestId,
            @Min(0) @Max(5) int quality) {
    }

    public record ReviewResponse(
            long vocabularyId,
            int quality,
            int repetitions,
            int intervalDays,
            double easeFactor,
            String dueAt,
            boolean idempotent) {
    }

    public record FlashcardStats(
            int dueCards,
            int newCards,
            int masteredCards,
            int reviewsToday,
            int totalReviews,
            int difficultCards,
            int forgottenCards) {
    }
}
