package com.czechpath.curriculum;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.czechpath.auth.AccountEmailService;
import com.czechpath.auth.AppUserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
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

@SpringBootTest(properties = "czechpath.all-lessons-free=true")
@AutoConfigureMockMvc
class FreeLaunchIntegrationTest {
    private static final AtomicInteger clientAddressCounter = new AtomicInteger(200);
    private final String email = "free-" + UUID.randomUUID() + "@example.test";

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
    void cleanAccount() {
        jdbc.update("DELETE FROM SPRING_SESSION WHERE PRINCIPAL_NAME=?", email);
        users.findByEmailIgnoreCase(email).ifPresent(users::delete);
    }

    @Test
    void signedInLearnersOpenPaidLessonsAndSignedOutVisitorsDoNot() throws Exception {
        mockMvc.perform(get("/api/public/site")).andExpect(jsonPath("$.allLessonsFree").value(true));
        mockMvc.perform(get("/api/curriculum/lessons/numbers-and-time"))
                .andExpect(jsonPath("$.premiumLocked").value(true));
        Cookie session = registerVerifyAndLogin(email);
        mockMvc.perform(get("/api/curriculum/lessons/numbers-and-time").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.premiumLocked").value(false))
                .andExpect(jsonPath("$.exercises").isNotEmpty());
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
                                        "Free Learner", email, "CzechPath!safe123"))))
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
