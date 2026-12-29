package com.czechpath.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Runs against a local stand-in for the provider. No real payment service is contacted. */
@SpringBootTest
@AutoConfigureMockMvc
class PaymentIntegrationTest {
    private static final String SECRET = "test-webhook-secret";
    private static final String EMAIL = "buyer@example.test";
    private static final HttpServer PROVIDER = fakeProvider();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    @DynamicPropertySource
    static void payments(DynamicPropertyRegistry registry) {
        registry.add("czechpath.payments.enabled", () -> "true");
        registry.add("czechpath.payments.razorpay.key-id", () -> "rzp_test_fake");
        registry.add("czechpath.payments.razorpay.key-secret", () -> "fake");
        registry.add("czechpath.payments.razorpay.webhook-secret", () -> SECRET);
        registry.add("czechpath.payments.razorpay.base-url",
                () -> "http://127.0.0.1:" + PROVIDER.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        PROVIDER.stop(0);
    }

    @Test
    void onlyASignedWebhookGrantsAccessAndARefundRevokesIt() throws Exception {
        jdbc.update("INSERT INTO users (email,password_hash,display_name,email_verified,enabled,created_at,updated_at) "
                + "VALUES (?,'x','Buyer',TRUE,TRUE,NOW(6),NOW(6))", EMAIL);
        long userId = jdbc.queryForObject("SELECT id FROM users WHERE email=?", Long.class, EMAIL);
        try {
            String request = "{\"region\":\"IN\",\"idempotencyKey\":\"test-key-0000000001\"}";
            for (int i = 0; i < 2; i++) {
                mvc.perform(post("/api/payments/checkout").with(user(EMAIL)).with(csrf())
                                .with(servlet -> {
                                    servlet.setRemoteAddr("10.30.40.50");
                                    return servlet;
                                })
                                .contentType(MediaType.APPLICATION_JSON).content(request))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.amountMinor").value(49900))
                        .andExpect(jsonPath("$.providerOrderId").value("order_test_1"));
            }
            assertThat(orders(userId)).isEqualTo(1);
            assertThat(access(userId)).isZero();

            String paid = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"pay_1\","
                    + "\"order_id\":\"order_test_1\",\"amount\":49900,\"currency\":\"INR\"}}}}";
            send(paid, "evt_1", "forged").andExpect(status().isBadRequest());
            assertThat(access(userId)).isZero();

            send(paid.replace("49900", "100"), "evt_low", null).andExpect(jsonPath("$.outcome").value("MISMATCH"));
            assertThat(access(userId)).isZero();

            send(paid, "evt_1", null).andExpect(jsonPath("$.outcome").value("GRANTED"));
            send(paid, "evt_1", null).andExpect(jsonPath("$.outcome").value("DUPLICATE"));
            assertThat(access(userId)).isEqualTo(1);

            String refund = "{\"event\":\"refund.processed\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"pay_1\","
                    + "\"order_id\":\"order_test_1\",\"amount\":49900,\"amount_refunded\":49900}}}}";
            send(refund, "evt_2", null).andExpect(jsonPath("$.outcome").value("REVOKED"));
            assertThat(access(userId)).isZero();

            send(paid, "evt_3", null).andExpect(jsonPath("$.outcome").value("ALREADY_REFUNDED"));
            assertThat(access(userId)).isZero();
        } finally {
            jdbc.update("DELETE FROM payment_events");
            jdbc.update("DELETE FROM payment_orders WHERE user_id=?", userId);
            jdbc.update("DELETE FROM users WHERE id=?", userId);
        }
    }

    private org.springframework.test.web.servlet.ResultActions send(String body, String eventId, String signature)
            throws Exception {
        String signed = signature != null ? signature : HexFormat.of().formatHex(Signatures.hmacSha256(
                SECRET.getBytes(StandardCharsets.UTF_8), body.getBytes(StandardCharsets.UTF_8)));
        return mvc.perform(post("/api/payments/webhooks/razorpay").contentType(MediaType.APPLICATION_JSON)
                .header("X-Razorpay-Signature", signed).header("x-razorpay-event-id", eventId).content(body));
    }

    private int orders(long userId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM payment_orders WHERE user_id=?", Integer.class, userId);
    }

    private int access(long userId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM access_entitlements WHERE user_id=? AND revoked_at IS NULL",
                Integer.class, userId);
    }

    private static HttpServer fakeProvider() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/v1/orders", exchange -> {
                byte[] reply = "{\"id\":\"order_test_1\"}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, reply.length);
                exchange.getResponseBody().write(reply);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
