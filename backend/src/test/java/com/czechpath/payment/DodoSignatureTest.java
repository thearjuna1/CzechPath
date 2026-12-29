package com.czechpath.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

class DodoSignatureTest {
    private final byte[] key = "0123456789abcdef".getBytes(StandardCharsets.UTF_8);
    private final DodoGateway gateway = new DodoGateway(new ObjectMapper(), RestClient.builder(), true, false,
            "dodo_test_x", "whsec_" + Base64.getEncoder().encodeToString(key), "pdt_1",
            "https://test.dodopayments.com", "http://localhost:5173");

    @Test
    void acceptsOnlyFreshCorrectlySignedEvents() {
        String body = "{\"type\":\"payment.succeeded\",\"data\":{\"payment_id\":\"pay_1\","
                + "\"metadata\":{\"czechpath_order\":\"7\"},\"product_cart\":[{\"product_id\":\"pdt_1\"}]}}";
        long now = Instant.now().getEpochSecond();

        var event = gateway.verify(headers(body, now)::get, bytes(body));
        assertThat(event.kind()).isEqualTo(PaymentGateway.Kind.PAID);
        assertThat(event.orderId()).isEqualTo(7L);
        assertThat(event.productMatches()).isTrue();

        assertThatThrownBy(() -> gateway.verify(headers(body, now)::get, bytes(body + " ")))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> gateway.verify(headers(body, now - 3600)::get, bytes(body)))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void liveKeysAreRefusedByDefault() {
        DodoGateway live = new DodoGateway(new ObjectMapper(), RestClient.builder(), true, false,
                "dodo_live_x", "whsec_eA==", "pdt_1", "https://live.dodopayments.com", "http://localhost:5173");
        assertThat(live.available()).isFalse();
        assertThat(gateway.available()).isTrue();
    }

    private Map<String, String> headers(String body, long timestamp) {
        String signature = Base64.getEncoder().encodeToString(
                Signatures.hmacSha256(key, bytes("msg_1." + timestamp + "." + body)));
        return Map.of("webhook-id", "msg_1", "webhook-timestamp", Long.toString(timestamp),
                "webhook-signature", "v1," + signature);
    }

    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }
}
