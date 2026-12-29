package com.czechpath.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Map;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** India, INR. Order creation plus signed webhooks. */
@Component
public class RazorpayGateway implements PaymentGateway {
    private final ObjectMapper json;
    private final boolean enabled;
    private final boolean allowLive;
    private final String keyId;
    private final String keySecret;
    private final String webhookSecret;
    private final RestClient http;

    public RazorpayGateway(ObjectMapper json, RestClient.Builder builder,
                           @Value("${czechpath.payments.enabled:false}") boolean enabled,
                           @Value("${czechpath.payments.allow-live:false}") boolean allowLive,
                           @Value("${czechpath.payments.razorpay.key-id:}") String keyId,
                           @Value("${czechpath.payments.razorpay.key-secret:}") String keySecret,
                           @Value("${czechpath.payments.razorpay.webhook-secret:}") String webhookSecret,
                           @Value("${czechpath.payments.razorpay.base-url:https://api.razorpay.com}") String baseUrl) {
        this.json = json;
        this.enabled = enabled;
        this.allowLive = allowLive;
        this.keyId = keyId;
        this.keySecret = keySecret;
        this.webhookSecret = webhookSecret;
        this.http = builder.baseUrl(baseUrl).build();
    }

    @Override
    public String provider() {
        return "RAZORPAY";
    }

    String publicKey() {
        return keyId;
    }

    @Override
    public boolean available() {
        // Real keys are refused unless live payments are explicitly allowed.
        return enabled && !keySecret.isBlank() && !webhookSecret.isBlank()
                && !keyId.isBlank() && (allowLive || keyId.startsWith("rzp_test_"));
    }

    @Override
    public Checkout createCheckout(Order order, Buyer buyer) {
        JsonNode response = http.post().uri("/v1/orders")
                .headers(headers -> headers.setBasicAuth(keyId, keySecret))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("amount", order.amountMinor(), "currency", order.currency(),
                        "receipt", "czechpath-" + order.id()))
                .retrieve().body(JsonNode.class);
        String id = response == null ? "" : response.path("id").asText();
        if (id.isBlank()) {
            throw new IllegalStateException("Razorpay returned no order id");
        }
        return new Checkout(id, null, keyId);
    }

    @Override
    public Event verify(Function<String, String> header, byte[] body) {
        String expected = HexFormat.of().formatHex(
                Signatures.hmacSha256(webhookSecret.getBytes(StandardCharsets.UTF_8), body));
        String eventId = header.apply("x-razorpay-event-id");
        if (!Signatures.matches(expected, header.apply("x-razorpay-signature")) || eventId == null) {
            throw Signatures.rejected();
        }
        try {
            JsonNode root = json.readTree(body);
            String type = root.path("event").asText();
            JsonNode payment = root.path("payload").path("payment").path("entity");
            JsonNode refund = root.path("payload").path("refund").path("entity");
            String orderId = payment.path("order_id").asText(null);
            String paymentId = payment.path("id").asText(refund.path("payment_id").asText(null));
            if ("payment.captured".equals(type)) {
                return new Event(eventId, type, Kind.PAID, null, orderId, paymentId,
                        payment.path("amount").asLong(), payment.path("currency").asText(), false, true);
            }
            if ("refund.processed".equals(type)) {
                long refunded = payment.path("amount_refunded").asLong(refund.path("amount").asLong());
                boolean full = payment.has("amount") && refunded >= payment.path("amount").asLong();
                return new Event(eventId, type, Kind.REFUNDED, null, orderId, paymentId, null, null, full, true);
            }
            return new Event(eventId, type, Kind.IGNORED, null, orderId, paymentId, null, null, false, true);
        } catch (IOException exception) {
            throw Signatures.rejected();
        }
    }
}
