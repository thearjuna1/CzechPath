package com.czechpath.tutor;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
class TutorIntegrationTest {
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

    @MockitoBean
    private OllamaTutorClient tutorClient;

    @AfterEach
    void cleanAccounts() {
        for (String email : createdEmails) {
            jdbc.update("DELETE FROM SPRING_SESSION WHERE PRINCIPAL_NAME=?", email);
            users.findByEmailIgnoreCase(email).ifPresent(users::delete);
        }
    }

    @Test
    void scenarioLevelAndDailyLimitAreEnforcedOnTheServer() throws Exception {
        String email = "tutor-limit-" + UUID.randomUUID() + "@example.test";
        createdEmails.add(email);
        Cookie session = registerVerifyAndLogin(email);
        when(tutorClient.reply(anyList())).thenReturn("CZ: Dobrý den.");

        mockMvc.perform(post("/api/tutor/chat").cookie(session).with(csrf()).with(ownAddress())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Ahoj\",\"scenario\":\"interview\",\"level\":\"A0\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/tutor/chat").cookie(session).with(csrf()).with(ownAddress())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Ahoj\",\"scenario\":\"cafe\",\"level\":\"A1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversation.scenario").value("cafe"))
                .andExpect(jsonPath("$.conversation.level").value("A1"));
        long userId = users.findByEmailIgnoreCase(email).orElseThrow().getId();
        jdbc.update("UPDATE tutor_usage SET message_count=30 WHERE user_id=?", userId);
        mockMvc.perform(post("/api/tutor/chat").cookie(session).with(csrf()).with(ownAddress())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"Ahoj\"}"))
                .andExpect(status().isTooManyRequests());
        mockMvc.perform(get("/api/tutor/usage").cookie(session))
                .andExpect(jsonPath("$.usedToday").value(30));
    }

    @Test
    void chatPersistsPrivateMessagesAndAllowsDeletion() throws Exception {
        String email = "tutor-" + UUID.randomUUID() + "@example.test";
        createdEmails.add(email);
        Cookie session = registerVerifyAndLogin(email);
        when(tutorClient.reply(anyList())).thenReturn("Děkuji means thank you.");

        mockMvc.perform(get("/api/tutor/conversations"))
                .andExpect(status().isUnauthorized());
        MvcResult chat = mockMvc.perform(post("/api/tutor/chat").cookie(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"What does Děkuji mean?","teachingLanguage":"en"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversation.title").value("What does Děkuji mean?"))
                .andExpect(jsonPath("$.userMessage.content").value("What does Děkuji mean?"))
                .andExpect(jsonPath("$.assistantMessage.content").value("Děkuji means thank you."))
                .andReturn();

        long conversationId = objectMapper.readTree(chat.getResponse().getContentAsString())
                .path("conversation").path("id").asLong();
        long userId = users.findByEmailIgnoreCase(email).orElseThrow().getId();
        org.junit.jupiter.api.Assertions.assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM tutor_conversations WHERE user_id=?", Integer.class, userId));
        org.junit.jupiter.api.Assertions.assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM tutor_messages WHERE conversation_id=?",
                Integer.class, conversationId));

        mockMvc.perform(get("/api/tutor/conversations").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(conversationId));
        mockMvc.perform(get("/api/tutor/conversations/{id}/messages", conversationId).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(delete("/api/tutor/conversations/{id}", conversationId)
                        .cookie(session).with(csrf()))
                .andExpect(status().isNoContent());
        org.junit.jupiter.api.Assertions.assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM tutor_conversations WHERE id=?", Integer.class, conversationId));
    }

    @Test
    void conversationsArePrivateAndChatInputIsValidated() throws Exception {
        String firstEmail = "tutor-owner-" + UUID.randomUUID() + "@example.test";
        String secondEmail = "tutor-other-" + UUID.randomUUID() + "@example.test";
        createdEmails.add(firstEmail);
        createdEmails.add(secondEmail);
        Cookie ownerSession = registerVerifyAndLogin(firstEmail);
        Cookie otherSession = registerVerifyAndLogin(secondEmail);
        when(tutorClient.reply(anyList())).thenReturn("Ahoj means hello.");

        MvcResult chat = mockMvc.perform(post("/api/tutor/chat").cookie(ownerSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"Ahoj?","teachingLanguage":"hi"}
                                """))
                .andExpect(status().isOk()).andReturn();
        long conversationId = objectMapper.readTree(chat.getResponse().getContentAsString())
                .path("conversation").path("id").asLong();

        mockMvc.perform(get("/api/tutor/conversations/{id}/messages", conversationId).cookie(otherSession))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/tutor/conversations/{id}", conversationId)
                        .cookie(otherSession).with(csrf()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/tutor/chat").cookie(ownerSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":" ","teachingLanguage":"en"}
                                """))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/tutor/chat").cookie(ownerSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"Ahoj","teachingLanguage":"xx"}
                                """))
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
                                        "Tutor Learner", email, "CzechPath!safe123"))))
                .andExpect(status().isAccepted());
        ArgumentCaptor<String> verificationToken = ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(emailService).sendVerification(
                org.mockito.ArgumentMatchers.eq(email), verificationToken.capture());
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

    /** Keeps this test's chat calls out of the per-address rate limit shared by the other tests. */
    private static org.springframework.test.web.servlet.request.RequestPostProcessor ownAddress() {
        return request -> {
            request.setRemoteAddr("10.20.30.40");
            return request;
        };
    }
}
