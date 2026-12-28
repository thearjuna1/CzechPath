package com.czechpath.voice;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.czechpath.auth.AccountEmailService;
import com.czechpath.auth.AppUserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
class VoicePracticeIntegrationTest {
    private static final AtomicInteger clientAddressCounter = new AtomicInteger(100);
    private final List<String> createdEmails = new ArrayList<>();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AppUserRepository users;

    @MockitoBean
    private AccountEmailService emailService;

    @AfterEach
    void cleanAccounts() {
        for (String email : createdEmails) {
            jdbc.update("DELETE FROM SPRING_SESSION WHERE PRINCIPAL_NAME=?", email);
            users.findByEmailIgnoreCase(email).ifPresent(users::delete);
        }
    }

    @Test
    void comparesCzechTextWithoutSavingRawTranscriptAndPersistsOwnHistory() throws Exception {
        String email = "voice-" + UUID.randomUUID() + "@example.test";
        createdEmails.add(email);
        Cookie session = registerVerifyAndLogin(email);
        long vocabularyId = jdbc.queryForObject("""
                SELECT v.id FROM vocabulary v
                JOIN lessons l ON l.id=v.lesson_id
                WHERE l.slug='hello-and-polite-words' AND l.is_preview=TRUE
                  AND v.czech_text='Děkuji'
                ORDER BY v.id LIMIT 1
                """, Long.class);

        mockMvc.perform(get("/api/voice/prompts?language=hi").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].meaning").isNotEmpty());

        UUID requestId = UUID.randomUUID();
        String request = objectMapper.writeValueAsString(
                new VoicePracticeDtos.AttemptRequest(requestId, "DĚKUJI!"));
        mockMvc.perform(post("/api/voice/practice/{id}", vocabularyId)
                        .cookie(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.textMatch").value(true))
                .andExpect(jsonPath("$.correctText").value("Děkuji"))
                .andExpect(jsonPath("$.totalAttempts").value(1))
                .andExpect(jsonPath("$.practicedWords").value(1))
                .andExpect(jsonPath("$.idempotent").value(false));

        mockMvc.perform(post("/api/voice/practice/{id}", vocabularyId)
                        .cookie(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new VoicePracticeDtos.AttemptRequest(requestId, "not saved"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.textMatch").value(true))
                .andExpect(jsonPath("$.idempotent").value(true))
                .andExpect(jsonPath("$.totalAttempts").value(1));

        mockMvc.perform(post("/api/voice/practice/{id}", vocabularyId)
                        .cookie(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new VoicePracticeDtos.AttemptRequest(UUID.randomUUID(), "Dekuji"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.textMatch").value(false))
                .andExpect(jsonPath("$.totalAttempts").value(2));
        mockMvc.perform(get("/api/voice/stats").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAttempts").value(2))
                .andExpect(jsonPath("$.matchingAttempts").value(1))
                .andExpect(jsonPath("$.practicedWords").value(1));

        org.junit.jupiter.api.Assertions.assertEquals(0, jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema=DATABASE() AND table_name='voice_practice_attempts'
                  AND column_name='transcript'
                """, Integer.class));
    }

    @Test
    void voiceApiRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/voice/prompts"))
                .andExpect(status().isUnauthorized());
    }

    private Cookie registerVerifyAndLogin(String email) throws Exception {
        RequestPostProcessor clientAddress = request -> {
            request.setRemoteAddr("192.0.2." + clientAddressCounter.incrementAndGet());
            return request;
        };
        mockMvc.perform(post("/api/auth/register").with(csrf()).with(clientAddress)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new com.czechpath.auth.AuthApiController.RegistrationRequest(
                                        "Voice Learner", email, "CzechPath!safe123"))))
                .andExpect(status().isAccepted());
        var token = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(emailService).sendVerification(eq(email), token.capture());
        mockMvc.perform(post("/api/auth/verify-email").with(csrf()).with(clientAddress)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new com.czechpath.auth.AuthApiController.TokenRequest(token.getValue()))))
                .andExpect(status().isOk());
        MvcResult login = mockMvc.perform(post("/api/auth/login").with(csrf()).with(clientAddress)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new com.czechpath.auth.AuthApiController.LoginRequest(
                                        email, "CzechPath!safe123"))))
                .andExpect(status().isOk()).andReturn();
        String setCookie = login.getResponse().getHeader("Set-Cookie");
        if (setCookie == null || !setCookie.startsWith("CZECHPATH_SESSION=")) {
            throw new IllegalStateException("Login did not create an authenticated session.");
        }
        return new Cookie("CZECHPATH_SESSION",
                setCookie.substring("CZECHPATH_SESSION=".length(), setCookie.indexOf(';')));
    }
}
