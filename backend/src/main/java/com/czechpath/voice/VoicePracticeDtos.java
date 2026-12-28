package com.czechpath.voice;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public final class VoicePracticeDtos {
    private VoicePracticeDtos() {
    }

    public record Prompt(
            long vocabularyId,
            String czechText,
            String pronunciation,
            String czechExample,
            String meaning,
            String lessonTitle) {
    }

    public record AttemptRequest(
            @NotNull UUID requestId,
            @NotBlank @Size(max = 200) String transcript) {
    }

    public record AttemptResponse(
            long vocabularyId,
            boolean textMatch,
            String correctText,
            int matchingAttempts,
            int totalAttempts,
            int practicedWords,
            boolean idempotent) {
    }

    public record Stats(int totalAttempts, int matchingAttempts, int practicedWords) {
    }
}
