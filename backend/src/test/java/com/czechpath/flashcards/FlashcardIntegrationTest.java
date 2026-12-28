package com.czechpath.flashcards;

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
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
class FlashcardIntegrationTest {
    private static final AtomicInteger clientAddressCounter = new AtomicInteger();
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
    void dueCardsUsePreferredLanguageAndReviewsPersistIdempotently() throws Exception {
        String email = "flashcard-" + UUID.randomUUID() + "@example.test";
        createdEmails.add(email);
        Cookie session = registerVerifyAndLogin(email);
        long vocabularyId = jdbc.queryForObject("""
                SELECT v.id FROM vocabulary v
                JOIN lessons l ON l.id=v.lesson_id
                WHERE l.slug='hello-and-polite-words' AND l.is_preview=TRUE
                ORDER BY v.id LIMIT 1
                """, Long.class);

        mockMvc.perform(get("/api/flashcards/due?limit=10").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].vocabularyId").value(vocabularyId))
                .andExpect(jsonPath("$[0].teachingText").isNotEmpty());
        mockMvc.perform(get("/api/flashcards/due?language=hi&limit=10").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].teachingText").isNotEmpty());

        UUID requestId = UUID.randomUUID();
        String request = objectMapper.writeValueAsString(
                new FlashcardDtos.ReviewRequest(requestId, 5));
        mockMvc.perform(post("/api/flashcards/{id}/review", vocabularyId)
                        .cookie(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.repetitions").value(1))
                .andExpect(jsonPath("$.intervalDays").value(1))
                .andExpect(jsonPath("$.idempotent").value(false));

        mockMvc.perform(post("/api/flashcards/{id}/review", vocabularyId)
                        .cookie(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.repetitions").value(1))
                .andExpect(jsonPath("$.idempotent").value(true));

        mockMvc.perform(post("/api/flashcards/{id}/review", vocabularyId)
                        .cookie(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new FlashcardDtos.ReviewRequest(UUID.randomUUID(), 5))))
                .andExpect(status().isConflict());

        Long userId = users.findByEmailIgnoreCase(email).orElseThrow().getId();
        org.junit.jupiter.api.Assertions.assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM flashcard_reviews WHERE user_id=?",
                Integer.class, userId));
        org.junit.jupiter.api.Assertions.assertEquals(1, jdbc.queryForObject(
                "SELECT repetitions FROM flashcard_progress WHERE user_id=? AND vocabulary_id=?",
                Integer.class, userId, vocabularyId));
        mockMvc.perform(get("/api/flashcards/stats").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReviews").value(1))
                .andExpect(jsonPath("$.reviewsToday").value(1));
        mockMvc.perform(get("/api/flashcards/due?limit=50").cookie(session))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .content().string(org.hamcrest.Matchers.not(
                                org.hamcrest.Matchers.containsString("\"vocabularyId\":" + vocabularyId))));
    }

    @Test
    void forgottenAndDifficultCardsAppearInTheirRevisionViews() throws Exception {
        String email = "flashcard-views-" + UUID.randomUUID() + "@example.test";
        createdEmails.add(email);
        Cookie session = registerVerifyAndLogin(email);
        long vocabularyId = jdbc.queryForObject("""
                SELECT v.id FROM vocabulary v JOIN lessons l ON l.id=v.lesson_id
                WHERE l.slug='hello-and-polite-words' ORDER BY v.id LIMIT 1
                """, Long.class);
        mockMvc.perform(get("/api/flashcards/due?view=forgotten").cookie(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(post("/api/flashcards/{id}/review", vocabularyId)
                        .cookie(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new FlashcardDtos.ReviewRequest(UUID.randomUUID(), 0))))
                .andExpect(status().isOk());
        for (String view : List.of("forgotten", "difficult", "recent")) {
            mockMvc.perform(get("/api/flashcards/due?view=" + view).cookie(session))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].vocabularyId").value(vocabularyId));
        }
        mockMvc.perform(get("/api/flashcards/due?view=mastered").cookie(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/flashcards/stats").cookie(session))
                .andExpect(jsonPath("$.forgottenCards").value(1))
                .andExpect(jsonPath("$.difficultCards").value(1));
        mockMvc.perform(get("/api/flashcards/due?view=nonsense").cookie(session))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reviewEndpointRequiresAuthenticationAndValidQuality() throws Exception {
        mockMvc.perform(get("/api/flashcards/due"))
                .andExpect(status().isUnauthorized());
        String email = "flashcard-invalid-" + UUID.randomUUID() + "@example.test";
        createdEmails.add(email);
        Cookie session = registerVerifyAndLogin(email);
        long vocabularyId = jdbc.queryForObject("""
                SELECT v.id FROM vocabulary v
                JOIN lessons l ON l.id=v.lesson_id
                WHERE l.slug='hello-and-polite-words' AND l.is_preview=TRUE
                ORDER BY v.id LIMIT 1
                """, Long.class);
        mockMvc.perform(post("/api/flashcards/{id}/review", vocabularyId)
                        .cookie(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"requestId":"%s","quality":6}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isBadRequest());
    }

    private Cookie registerVerifyAndLogin(String email) throws Exception {
        RequestPostProcessor clientAddress = request -> {
            int suffix = clientAddressCounter.incrementAndGet();
            request.setRemoteAddr("192.0.2." + suffix);
            return request;
        };
        mockMvc.perform(post("/api/auth/register").with(csrf()).with(clientAddress)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new com.czechpath.auth.AuthApiController.RegistrationRequest(
                                        "Flashcard Learner", email, "CzechPath!safe123"))))
                .andExpect(status().isAccepted());
        ArgumentCaptor<String> verificationToken = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendVerification(eq(email), verificationToken.capture());
        mockMvc.perform(post("/api/auth/verify-email").with(csrf()).with(clientAddress)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new com.czechpath.auth.AuthApiController.TokenRequest(
                                        verificationToken.getValue()))))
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
