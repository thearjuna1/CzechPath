package com.czechpath.language;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.Locale;
import org.junit.jupiter.api.Test;

class TextRulesTest {
    private static String spaced(String value, boolean ignoreMarks) {
        return TextRules.normalize(value, Locale.ROOT, false, ignoreMarks);
    }

    @Test
    void punctuationOfOtherScriptsIsIgnoredAtTheEdges() {
        assertEquals(spaced("مرحبا", false), spaced("مرحبا؟", false));
        assertEquals(spaced("dónde", false), spaced("¿Dónde?", false));
        assertEquals("你好", TextRules.normalize("你 好。", Locale.ROOT, true, false));
    }

    @Test
    void onlyOptionalMarksAreRemovedWhenAsked() {
        assertEquals(spaced("مرحبا", true), spaced("مَرْحَبًا", true));
        assertNotEquals(spaced("की", true), spaced("क", true));
        assertNotEquals(spaced("が", true), spaced("か", true));
        assertEquals(spaced("한글", false), spaced("한글", true));
    }

    @Test
    void lowercaseFollowsTheLearningLanguage() {
        assertEquals("ışık", TextRules.normalize("IŞIK", Locale.forLanguageTag("tr"), false, false));
    }
}
