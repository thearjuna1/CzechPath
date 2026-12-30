package com.czechpath.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public final class AdminLanguageDtos {
    private AdminLanguageDtos() {
    }

    public record LanguageInput(
            @NotBlank @Pattern(regexp = "[a-z]{2,3}(-[a-z]{2,4})?") String code,
            @NotBlank @Size(max = 80) String name,
            @NotBlank @Size(max = 80) String nativeName,
            @Size(max = 16) String flag,
            @NotBlank @Pattern(regexp = "[A-Z][a-z]{3}") String script,
            @NotBlank @Pattern(regexp = "LTR|RTL") String direction,
            @NotBlank @Size(max = 16) @Pattern(regexp = "[A-Za-z]{2,3}(-[A-Za-z0-9]{2,8})*") String speechLocale,
            @NotNull @DecimalMin("0.50") @DecimalMax("1.50") BigDecimal speechRate,
            @Size(max = 40) String pronunciationSystem,
            @NotBlank @Pattern(regexp = "SPACES|CHARACTERS") String wordSeparation,
            @NotEmpty List<@Pattern(regexp = "A0|A1|A2|B1|B2|C1|C2") String> levels,
            boolean published) {
    }

    public record NewCourse(
            @NotBlank String language,
            @NotBlank @Pattern(regexp = "A0|A1|A2|B1|B2|C1|C2") String level,
            @NotBlank @Pattern(regexp = "[a-z0-9]+(-[a-z0-9]+)*") @Size(max = 56) String slug,
            @NotNull @Valid AdminDtos.CatalogueText en,
            @NotNull @Valid AdminDtos.CatalogueText hi) {
    }
}
