package com.czechpath.language;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

/** A language that can be studied. Explanations are a separate choice (English or Hindi). */
public record LearningLanguage(long id, String code, String name, String nativeName, String flag, String script,
                               String direction, String speechLocale, BigDecimal speechRate,
                               String pronunciationSystem, String wordSeparation, boolean published,
                               int sortOrder, List<String> levels) {

    /** The language CzechPath started with. It cannot be deleted or unpublished. */
    public static final String DEFAULT_CODE = "cs";

    public Locale locale() {
        return Locale.forLanguageTag(code);
    }

    /** True for writing systems that do not put spaces between words, such as Chinese or Thai. */
    public boolean joinsWithoutSpaces() {
        return "CHARACTERS".equals(wordSeparation);
    }
}
