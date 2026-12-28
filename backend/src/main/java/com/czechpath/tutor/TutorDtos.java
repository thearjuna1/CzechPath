package com.czechpath.tutor;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public final class TutorDtos {
    private TutorDtos() {
    }

    public record ChatRequest(
            Long conversationId,
            @NotBlank @Size(max = 2000) String message,
            @Pattern(regexp = "en|hi") String teachingLanguage) {
    }

    public record Conversation(long id, String title, String teachingLanguage, Instant updatedAt, long version) {
    }

    public record Message(long id, String role, String content, Instant createdAt) {
    }

    public record ChatResponse(
            Conversation conversation,
            Message userMessage,
            Message assistantMessage) {
    }

    record OllamaMessage(String role, String content) {
    }

    record OllamaRequest(String model, List<OllamaMessage> messages, boolean stream) {
    }

    record OllamaResponse(OllamaMessage message) {
    }
}
