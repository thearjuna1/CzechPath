package com.czechpath.auth;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ProfileUpdateRequest(
        @NotBlank @Size(max = 100) String displayName,
        @NotNull @Pattern(regexp = "en|hi") String teachingLanguage,
        @Min(10) @Max(1000) int dailyXpGoal,
        @NotBlank @Size(max = 64) String timezone,
        @NotNull @Pattern(regexp = "FEMALE|MALE") String voiceGender) {
}
