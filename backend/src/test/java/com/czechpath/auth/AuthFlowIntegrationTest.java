package com.czechpath.auth;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;

@SpringBootTest
@AutoConfigureMockMvc
class AuthFlowIntegrationTest {
    private final List<String> createdEmails = new ArrayList<>();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AppUserRepository users;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AvatarStorageService avatarStorage;

    @MockitoBean
    private AccountEmailService emailService;

    @AfterEach
    void cleanTestAccounts() {
        for (String email : createdEmails) {
            jdbcTemplate.update("DELETE FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?", email);
            users.findByEmailIgnoreCase(email).ifPresent(user -> {
                avatarStorage.deleteIfPresent(user.getProfile().getAvatarPath());
                users.delete(user);
            });
        }
        createdEmails.clear();
    }

    @Autowired
    private AccountDeletionService accountDeletion;

    @Test
    void deletingAnAccountErasesItAndKeepsOnlyAnonymousPaymentRecords() {
        String plain = newTestEmail("delete-plain");
        String buyer = newTestEmail("delete-buyer");
        String hash = new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode("Right-passw0rd!");
        for (String email : List.of(plain, buyer)) {
            jdbcTemplate.update("INSERT INTO users (email,password_hash,display_name,email_verified,enabled,"
                    + "created_at,updated_at) VALUES (?,?,'Leaver',TRUE,TRUE,NOW(6),NOW(6))", email, hash);
        }
        long buyerId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email=?", Long.class, buyer);
        jdbcTemplate.update("INSERT INTO user_preferences (user_id) VALUES (?)", buyerId);
        jdbcTemplate.update("INSERT INTO payment_orders (user_id,provider,region_code,currency,amount_minor,status,"
                + "idempotency_key,created_at,updated_at) VALUES (?,'RAZORPAY','IN','INR',49900,'PAID',"
                + "'delete-key-00000001',NOW(6),NOW(6))", buyerId);
        try {
            org.junit.jupiter.api.Assertions.assertThrows(
                    org.springframework.web.server.ResponseStatusException.class,
                    () -> accountDeletion.delete(plain, "wrong"));
            accountDeletion.delete(plain, "Right-passw0rd!");
            accountDeletion.delete(buyer, "Right-passw0rd!");

            org.junit.jupiter.api.Assertions.assertEquals(0, jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM users WHERE email IN (?,?)", Integer.class, plain, buyer));
            org.junit.jupiter.api.Assertions.assertEquals("Deleted account", jdbcTemplate.queryForObject(
                    "SELECT display_name FROM users WHERE id=?", String.class, buyerId));
            org.junit.jupiter.api.Assertions.assertEquals(1, jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM payment_orders WHERE user_id=?", Integer.class, buyerId));
        } finally {
            jdbcTemplate.update("DELETE FROM payment_orders WHERE user_id=?", buyerId);
            jdbcTemplate.update("DELETE FROM users WHERE id=?", buyerId);
        }
    }

    @Test
    void registersVerifiesLogsInUpdatesProfileAndLogsOut() throws Exception {
        String email = newTestEmail("phase2");
        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AuthApiController.RegistrationRequest("Learner", email, "CzechPath!safe123"))))
                .andExpect(status().isAccepted());

        AppUser storedUser = users.findByEmailIgnoreCase(email).orElseThrow();
        org.junit.jupiter.api.Assertions.assertTrue(storedUser.getPasswordHash().startsWith("$2a$12$"));
        org.junit.jupiter.api.Assertions.assertEquals("ROLE_STUDENT",
                storedUser.getRoles().iterator().next().getName());

        ArgumentCaptor<String> verificationToken = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendVerification(eq(email), verificationToken.capture());
        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AuthApiController.LoginRequest(email, "CzechPath!safe123"))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/verify-email")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AuthApiController.TokenRequest(verificationToken.getValue()))))
                .andExpect(status().isOk());

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AuthApiController.LoginRequest(email, "CzechPath!safe123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailVerified").value(true))
                .andExpect(jsonPath("$.teachingLanguage").value("en"))
                .andReturn();
        String sessionCookie = login.getResponse().getHeader("Set-Cookie");
        org.junit.jupiter.api.Assertions.assertNotNull(sessionCookie);
        org.junit.jupiter.api.Assertions.assertTrue(sessionCookie.contains("CZECHPATH_SESSION="));
        org.junit.jupiter.api.Assertions.assertTrue(sessionCookie.toLowerCase().contains("httponly"));
        Cookie session = sessionCookie(login);

        mockMvc.perform(get("/api/users/me").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
        mockMvc.perform(put("/api/users/me")
                        .cookie(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"Learner Two","teachingLanguage":"hi","dailyXpGoal":40,
                                 "timezone":"Asia/Kolkata","voiceGender":"MALE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Learner Two"))
                .andExpect(jsonPath("$.teachingLanguage").value("hi"))
                .andExpect(jsonPath("$.timezone").value("Asia/Kolkata"));
        mockMvc.perform(multipart("/api/users/me/avatar")
                        .file(new MockMultipartFile("file", "avatar.jpg", "image/jpeg", sampleImage()))
                        .cookie(session)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").value("/api/users/me/avatar"));
        mockMvc.perform(get("/api/users/me/avatar").cookie(session))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentType(MediaType.IMAGE_PNG));

        mockMvc.perform(get("/api/admin/access").cookie(session))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/auth/logout").cookie(session).with(csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/auth/me").cookie(session))
                .andExpect(status().isNoContent());
    }

    @Test
    void passwordResetIsOneTimeAndInvalidatesExistingSessions() throws Exception {
        String email = newTestEmail("reset");
        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AuthApiController.RegistrationRequest("Learner", email, "CzechPath!safe123"))))
                .andExpect(status().isAccepted());
        ArgumentCaptor<String> verificationToken = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendVerification(eq(email), verificationToken.capture());
        mockMvc.perform(post("/api/auth/verify-email")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AuthApiController.TokenRequest(verificationToken.getValue()))))
                .andExpect(status().isOk());

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AuthApiController.LoginRequest(email, "CzechPath!safe123"))))
                .andExpect(status().isOk())
                .andReturn();
        Cookie existingSession = sessionCookie(login);

        mockMvc.perform(post("/api/auth/password-reset/request")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AuthApiController.EmailRequest(email))))
                .andExpect(status().isAccepted());
        ArgumentCaptor<String> resetToken = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordReset(eq(email), resetToken.capture());

        mockMvc.perform(post("/api/auth/password-reset/complete")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AuthApiController.PasswordResetRequest(
                                        resetToken.getValue(), "CzechPath!new456"))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/auth/me").cookie(existingSession))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/auth/password-reset/complete")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AuthApiController.PasswordResetRequest(
                                        resetToken.getValue(), "CzechPath!new456"))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AuthApiController.LoginRequest(email, "CzechPath!new456"))))
                .andExpect(status().isOk());
    }

    @Test
    void requiresCsrfForStateChangingRequestsAndValidatesInput() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"Learner","email":"invalid","password":"short"}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"Learner","email":"invalid","password":"CzechPath!safe123"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rateLimitsRepeatedRegistrationRequestsByClientAddress() throws Exception {
        String body = """
                {"displayName":"Learner","email":"invalid","password":"CzechPath!safe123"}
                """;
        for (int attempt = 0; attempt < 5; attempt++) {
            mockMvc.perform(post("/api/auth/register")
                            .with(csrf())
                            .with(request -> {
                                request.setRemoteAddr("198.51.100.23");
                                return request;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .with(request -> {
                            request.setRemoteAddr("198.51.100.23");
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().is(429))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string("Retry-After", "60"));
    }

    @Test
    void awardsIdempotentXpUpdatesStreakAndBuildsPrivateGamificationSnapshot() throws Exception {
        String email = newTestEmail("gamification");
        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AuthApiController.RegistrationRequest(
                                        "XP Learner", email, "CzechPath!phase512"))))
                .andExpect(status().isAccepted());
        ArgumentCaptor<String> verificationToken = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendVerification(eq(email), verificationToken.capture());
        mockMvc.perform(post("/api/auth/verify-email")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AuthApiController.TokenRequest(verificationToken.getValue()))))
                .andExpect(status().isOk());
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AuthApiController.LoginRequest(email, "CzechPath!phase512"))))
                .andExpect(status().isOk())
                .andReturn();
        Cookie session = sessionCookie(login);

        Long exerciseId = (Long) jdbcTemplate.queryForObject(
                "SELECT id FROM lesson_exercises WHERE exercise_type='MULTIPLE_CHOICE' "
                        + "AND sort_order=0 LIMIT 1",
                Long.class);
        for (int attempt = 0; attempt < 2; attempt++) {
            mockMvc.perform(post("/api/curriculum/exercises/" + exerciseId + "/submit")
                            .cookie(session)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("answer", "Dobrý den"))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.correct").value(true));
        }

        mockMvc.perform(get("/api/gamification/progress").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalXp").value(5))
                .andExpect(jsonPath("$.level").value(1))
                .andExpect(jsonPath("$.currentStreak").value(1))
                .andExpect(jsonPath("$.exercisesCompleted").value(1));
        mockMvc.perform(get("/api/gamification/leaderboard").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries").isArray());
        mockMvc.perform(put("/api/gamification/privacy")
                        .cookie(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"participate\":false,\"displayNameMode\":\"ANON\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/gamification/progress"))
                .andExpect(status().isUnauthorized());

        Integer xpCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM xp_transactions x JOIN users u ON u.id=x.user_id WHERE u.email=?",
                Integer.class, email);
        Integer streak = jdbcTemplate.queryForObject(
                "SELECT current_streak FROM streak_states s JOIN users u ON u.id=s.user_id WHERE u.email=?",
                Integer.class, email);
        org.junit.jupiter.api.Assertions.assertEquals(1, xpCount);
        org.junit.jupiter.api.Assertions.assertEquals(1, streak);
    }

    @Test
    void validatesAllThirteenExerciseTypesAndPersistsAttempts() throws Exception {
        String email = newTestEmail("exercises");
        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AuthApiController.RegistrationRequest(
                                        "Exercise Learner", email, "CzechPath!exercise123"))))
                .andExpect(status().isAccepted());
        ArgumentCaptor<String> verificationToken = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendVerification(eq(email), verificationToken.capture());
        mockMvc.perform(post("/api/auth/verify-email")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AuthApiController.TokenRequest(verificationToken.getValue()))))
                .andExpect(status().isOk());

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AuthApiController.LoginRequest(email, "CzechPath!exercise123"))))
                .andExpect(status().isOk())
                .andReturn();
        Cookie session = sessionCookie(login);

        List<Map<String, Object>> exercises = jdbcTemplate.queryForList("""
                SELECT id,exercise_type,answer_czech,options_json
                FROM lesson_exercises
                WHERE lesson_id=(SELECT id FROM lessons WHERE slug='hello-and-polite-words')
                  AND exercise_type IN (
                  'MULTIPLE_CHOICE','TRANSLATION','FILL_IN_THE_BLANKS','WORD_MATCHING',
                  'SENTENCE_ORDERING','LISTENING_COMPREHENSION','CORRECT_SPELLING',
                  'VOCABULARY_RECALL','GRAMMAR_CORRECTION','SENTENCE_CONSTRUCTION',
                  'READING_COMPREHENSION','WRITING','SPEAKING')
                ORDER BY exercise_type
                """);
        org.junit.jupiter.api.Assertions.assertEquals(13, exercises.size());

        for (Map<String, Object> exercise : exercises) {
            String type = (String) exercise.get("exercise_type");
            String answer = switch (type) {
                case "SENTENCE_ORDERING", "SENTENCE_CONSTRUCTION" ->
                        "[\"Dobrý\",\"den\"]";
                case "WORD_MATCHING" ->
                        "{\"Ahoj\":\"Hello\",\"Děkuji\":\"Thank you\",\"Prosím\":\"Please\"}";
                default -> (String) exercise.get("answer_czech");
            };
            mockMvc.perform(post("/api/curriculum/exercises/" + exercise.get("id") + "/submit")
                            .cookie(session)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("answer", answer))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.correct").value(true))
                    .andExpect(jsonPath("$.scorePercent").value(100));
        }

        mockMvc.perform(get("/api/curriculum/exercises/history").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(13));
        mockMvc.perform(get("/api/curriculum/exercises/history"))
                .andExpect(status().isUnauthorized());

        Long spellingId = (Long) jdbcTemplate.queryForObject(
                "SELECT e.id FROM lesson_exercises e JOIN lessons l ON l.id=e.lesson_id "
                        + "WHERE l.slug='hello-and-polite-words' AND e.exercise_type='CORRECT_SPELLING'",
                Long.class);
        mockMvc.perform(post("/api/curriculum/exercises/" + spellingId + "/submit")
                        .cookie(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("answer", "Dekuji"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correct").value(false))
                .andExpect(jsonPath("$.scorePercent").value(0))
                .andExpect(jsonPath("$.mistakeCount").value(1));

        Integer attemptCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM exercise_attempts ea JOIN users u ON u.id=ea.user_id WHERE u.email=?",
                Integer.class, email);
        org.junit.jupiter.api.Assertions.assertEquals(14, attemptCount);
        Integer mistakeCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM exercise_mistakes em JOIN exercise_attempts ea ON ea.id=em.attempt_id "
                        + "JOIN users u ON u.id=ea.user_id WHERE u.email=?",
                Integer.class, email);
        org.junit.jupiter.api.Assertions.assertEquals(1, mistakeCount);
    }

    private static Cookie sessionCookie(MvcResult result) {
        String header = result.getResponse().getHeader("Set-Cookie");
        org.junit.jupiter.api.Assertions.assertNotNull(header);
        String value = header.substring("CZECHPATH_SESSION=".length(), header.indexOf(';'));
        return new Cookie("CZECHPATH_SESSION", value);
    }

    private String newTestEmail(String prefix) {
        String email = prefix + "-" + UUID.randomUUID() + "@example.test";
        createdEmails.add(email);
        return email;
    }

    private static byte[] sampleImage() throws Exception {
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, 0x3366cc);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }
}
