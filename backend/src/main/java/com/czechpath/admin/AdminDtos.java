package com.czechpath.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class AdminDtos {
    private AdminDtos() {
    }

    public record LessonText(@NotBlank @Size(max = 160) String title,
                             @NotBlank @Size(max = 500) String objective) {
    }

    public record NewLesson(long courseId, Long unitId,
                            @NotBlank @Pattern(regexp = "[a-z0-9]+(-[a-z0-9]+)*") @Size(max = 64) String slug,
                            @NotNull @Valid LessonText en, @NotNull @Valid LessonText hi) {
    }

    public record LessonUpdate(boolean published, boolean preview, @Min(1) @Max(120) int estimatedMinutes,
                               @NotNull @Valid LessonText en, @NotNull @Valid LessonText hi) {
    }

    public record SectionInput(@NotBlank @Size(max = 160) String titleEn, @NotBlank @Size(max = 5000) String bodyEn,
                               @NotBlank @Size(max = 160) String titleHi, @NotBlank @Size(max = 5000) String bodyHi) {
    }

    public record WordInput(@NotBlank @Size(max = 120) String czech, @Size(max = 160) String pronunciation,
                            @Size(max = 300) String example, @NotBlank @Size(max = 300) String en,
                            @NotBlank @Size(max = 300) String hi) {
    }

    public record ExerciseInput(@NotBlank String type, @NotNull @Size(max = 500) String promptCzech,
                                @NotNull List<@NotBlank String> answers, @NotNull List<@NotBlank String> choices,
                                @NotBlank @Size(max = 500) String promptEn, @Size(max = 1000) String feedbackEn,
                                @NotBlank @Size(max = 500) String promptHi, @Size(max = 1000) String feedbackHi,
                                List<@NotBlank String> choicesEn, List<@NotBlank String> answersEn,
                                List<@NotBlank String> choicesHi, List<@NotBlank String> answersHi,
                                @Size(max = 2000) String passage, List<@NotBlank String> pairs,
                                List<@NotBlank String> pairsHi) {
    }

    public record PriceInput(@Positive long amountMinor, @NotBlank @Size(max = 32) String displayAmount,
                             boolean active) {
    }

    public record CatalogueText(@NotBlank @Size(max = 160) String title, @Size(max = 1000) String description) {
    }

    public record CatalogueInput(boolean published, @NotNull @Valid CatalogueText en,
                                 @NotNull @Valid CatalogueText hi) {
    }

    public record NewUnit(long courseId,
                          @NotBlank @Pattern(regexp = "[a-z0-9]+(-[a-z0-9]+)*") @Size(max = 64) String slug,
                          @NotNull @Valid CatalogueText en, @NotNull @Valid CatalogueText hi) {
    }

    public record LevelInput(@NotBlank @Size(max = 80) String title) {
    }

    public record AccessInput(boolean lifetime) {
    }
}
