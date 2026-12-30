package com.czechpath.language;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** How typed and spoken answers are compared, for any writing system. */
public final class TextRules {
    private static final Pattern EDGE_PUNCTUATION = Pattern.compile("^[\\p{P}\\s]+|[\\p{P}\\s]+$",
            Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern SPACES = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);
    /**
     * Optional marks only: Latin/Greek/Cyrillic accents, Arabic vowel signs and Hebrew points. Marks that
     * are part of the spelling in other scripts, such as Devanagari vowel signs, are kept.
     */
    private static final Pattern OPTIONAL_MARKS =
            Pattern.compile("[\\u0300-\\u036F\\u064B-\\u065F\\u0670\\u0591-\\u05BD\\u05BF\\u05C1\\u05C2\\u05C4\\u05C5\\u05C7]");

    private TextRules() {
    }

    public static String normalize(String value, Locale locale, boolean joinsWithoutSpaces,
                                   boolean ignoreMarks) {
        if (value == null) {
            return "";
        }
        String text = Normalizer.normalize(value, Normalizer.Form.NFC).strip().toLowerCase(locale);
        String trimmed = EDGE_PUNCTUATION.matcher(text).replaceAll("");
        // An answer that is only punctuation is still compared as typed.
        text = trimmed.isEmpty() ? text : trimmed;
        text = SPACES.matcher(text).replaceAll(joinsWithoutSpaces ? "" : " ");
        if (ignoreMarks) {
            text = Normalizer.normalize(OPTIONAL_MARKS.matcher(
                    Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll(""), Normalizer.Form.NFC);
        }
        return text;
    }
}
