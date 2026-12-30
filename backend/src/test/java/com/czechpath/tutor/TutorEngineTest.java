package com.czechpath.tutor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.czechpath.tutor.TutorDtos.Message;
import com.czechpath.tutor.TutorDtos.OllamaMessage;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class TutorEngineTest {
    private final OllamaTutorClient client = mock(OllamaTutorClient.class);
    private final TutorEngine engine = new TutorEngine(client);

    private static final String WRONG = """
            {"has_error":true,"corrected":"Chci jedno mléko.",
             "explanation":"Mléko is neuter."}""";
    private static final String GOOD = """
            {"line":"Dobře. Chcete chleba?","translation":"Fine. Do you want bread?"}""";

    private void modelSays(String first, String... next) {
        when(client.reply(anyList(), any(), anyInt(), anyDouble())).thenReturn(first, next);
    }

    private static TutorEngine.Turn turn(String teaching, String level, String message) {
        return new TutorEngine.Turn(teaching, TutorScenarios.require("free"), level, "cs", "Czech",
                List.of(), message);
    }

    @Test
    void putsTheCorrectionBeforeTheConversation() {
        modelSays(WRONG, GOOD);
        assertEquals("""
                Correction:
                CZ: Chci jedno mléko.
                Mléko is neuter.

                CZ: Dobře. Chcete chleba?
                Fine. Do you want bread?""", engine.answer(turn("en", "A0", "Chci jeden mléko.")));
    }

    @Test
    void ignoresACorrectionThatChangesOnlyPunctuation() {
        modelSays("""
                {"has_error":true,"corrected":"Ahoj!","explanation":"x"}""", GOOD);
        assertFalse(engine.answer(turn("en", "A0", "ahoj")).contains("Correction"));
    }

    @Test
    void asksAgainWhenTheReplyIsCutOffOrTooHardForTheLevel() {
        modelSays(WRONG, null,
                "{\"line\":\"Chtěl byste k tomu ještě nějaké čerstvé pečivo z naší pekárny?\",\"translation\":\"x\"}",
                GOOD);
        assertTrue(engine.answer(turn("en", "A0", "Chci jeden mléko.")).endsWith("Do you want bread?"));
    }

    @Test
    void failsInsteadOfShowingAPartialAnswer() {
        modelSays(WRONG, null, null, null);
        assertThrows(ResponseStatusException.class, () -> engine.answer(turn("en", "A0", "Chci jeden mléko.")));
    }

    @Test
    void decidesOnTheServerWhatIsAQuestionAboutTheLanguage() {
        assertTrue(TutorEngine.asksAboutLanguage("What does 'děkuji' mean?"));
        assertTrue(TutorEngine.asksAboutLanguage("'nádraží' का क्या मतलब है?"));
        assertTrue(TutorEngine.asksAboutLanguage("Co znamená 'nádraží'?"));
        assertFalse(TutorEngine.asksAboutLanguage("Promiňte, kde je nádraží?"));
        assertFalse(TutorEngine.asksAboutLanguage("Jsem z Indie."));
    }

    @Test
    void historyShowsTheModelOnlyCorrectedSentences() {
        Instant now = Instant.now();
        List<OllamaMessage> history = TutorEngine.history(List.of(
                new Message(1, "user", "Chci jeden mléko.", now),
                new Message(2, "assistant", "Correction:\nCZ: Chci jedno mléko.\nWhy.\n\nCZ: Dobře.\nFine.", now)));
        assertEquals("Chci jedno mléko.", history.get(0).content());
        assertEquals("Dobře.", history.get(1).content());
    }
}
