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
            @Pattern(regexp = "en|hi") String teachingLanguage,
            @Size(max = 32) String scenario,
            @Pattern(regexp = "A0|A1|A2|B1|B2|C1|C2") String level,
            @Size(max = 16) String targetLanguage) {
    }

    public record Conversation(long id, String title, String teachingLanguage, Instant updatedAt, long version,
                               String scenario, String level, String targetLanguage) {
    }

    public record Message(long id, String role, String content, Instant createdAt) {
    }

    public record ChatResponse(
            Conversation conversation,
            Message userMessage,
            Message assistantMessage) {
    }

    public record Usage(int usedToday, int dailyLimit, String suggestedLevel, boolean available) {
    }

    record OllamaMessage(String role, String content) {
    }

    record OllamaRequest(String model, List<OllamaMessage> messages, boolean stream,
                        java.util.Map<String, Object> options,
                        @com.fasterxml.jackson.annotation.JsonInclude(
                                com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL) Object format) {
    }

    record OllamaResponse(OllamaMessage message,
                          @com.fasterxml.jackson.annotation.JsonProperty("done_reason") String doneReason) {
    }
}
