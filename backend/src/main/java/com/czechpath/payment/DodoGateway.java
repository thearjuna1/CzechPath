package com.czechpath.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * International checkout. The price charged is the one set on the product in the Dodo dashboard.
 * Webhooks follow the Standard Webhooks signature scheme.
 */
@Component
public class DodoGateway implements PaymentGateway {
    private static final long TOLERANCE_SECONDS = 300;

    private final ObjectMapper json;
    private final boolean enabled;
    private final boolean allowLive;
    private final String apiKey;
    private final String webhookSecret;
    private final String productId;
    private final String returnUrl;
    private final String baseUrl;
    private final RestClient http;

    public DodoGateway(ObjectMapper json, RestClient.Builder builder,
                       @Value("${czechpath.payments.enabled:false}") boolean enabled,
                       @Value("${czechpath.payments.allow-live:false}") boolean allowLive,
                       @Value("${czechpath.payments.dodo.api-key:}") String apiKey,
                       @Value("${czechpath.payments.dodo.webhook-secret:}") String webhookSecret,
                       @Value("${czechpath.payments.dodo.product-id:}") String productId,
                       @Value("${czechpath.payments.dodo.base-url:https://test.dodopayments.com}") String baseUrl,
                       @Value("${czechpath.app-base-url}") String appBaseUrl) {
        this.json = json;
        this.enabled = enabled;
        this.allowLive = allowLive;
        this.apiKey = apiKey;
        this.webhookSecret = webhookSecret;
        this.productId = productId;
        this.returnUrl = appBaseUrl + "/pricing?checkout=return";
        this.baseUrl = baseUrl;
        this.http = builder.baseUrl(baseUrl).build();
    }

    @Override
    public String provider() {
        return "DODO";
    }

    @Override
    public boolean available() {
        boolean live = apiKey.startsWith("dodo_live_") || baseUrl.contains("live.dodopayments.com");
        return enabled && !apiKey.isBlank() && !webhookSecret.isBlank() && !productId.isBlank() && (allowLive || !live);
    }

    @Override
    public Checkout createCheckout(Order order, Buyer buyer) {
        JsonNode response = http.post().uri("/checkouts")
                .headers(headers -> headers.setBearerAuth(apiKey))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "product_cart", List.of(Map.of("product_id", productId, "quantity", 1)),
                        "customer", Map.of("email", buyer.email(), "name", buyer.name()),
                        "metadata", Map.of("czechpath_order", Long.toString(order.id())),
                        "return_url", returnUrl))
                .retrieve().body(JsonNode.class);
        String id = response == null ? "" : response.path("session_id").asText();
        String url = response == null ? "" : response.path("checkout_url").asText();
        if (id.isBlank() || !url.startsWith("https://")) {
            throw new IllegalStateException("Dodo returned no checkout session");
        }
        return new Checkout(id, url, null);
    }

    private static Long number(JsonNode data, String field) {
        return data.path(field).canConvertToLong() ? data.path(field).asLong() : null;
    }

    @Override
    public Event verify(Function<String, String> header, byte[] body) {
        String id = header.apply("webhook-id");
        String timestamp = header.apply("webhook-timestamp");
        String signatures = header.apply("webhook-signature");
        if (id == null || timestamp == null || signatures == null) {
            throw Signatures.rejected();
        }
        try {
            if (Math.abs(Instant.now().getEpochSecond() - Long.parseLong(timestamp)) > TOLERANCE_SECONDS) {
                throw Signatures.rejected();
            }
            byte[] key = Base64.getDecoder().decode(webhookSecret.replaceFirst("^whsec_", ""));
            byte[] prefix = (id + "." + timestamp + ".").getBytes(StandardCharsets.UTF_8);
            byte[] content = Arrays.copyOf(prefix, prefix.length + body.length);
            System.arraycopy(body, 0, content, prefix.length, body.length);
            String expected = "v1," + Base64.getEncoder().encodeToString(Signatures.hmacSha256(key, content));
            if (Arrays.stream(signatures.split(" ")).noneMatch(value -> Signatures.matches(expected, value))) {
                throw Signatures.rejected();
            }
            JsonNode root = json.readTree(body);
            String type = root.path("type").asText();
            JsonNode data = root.path("data");
            String paymentId = data.path("payment_id").asText(null);
            String reference = data.path("metadata").path("czechpath_order").asText("");
            Long orderId = reference.matches("[0-9]{1,18}") ? Long.valueOf(reference) : null;
            if ("payment.succeeded".equals(type)) {
                boolean product = false;
                for (JsonNode item : data.path("product_cart")) {
                    product |= productId.equals(item.path("product_id").asText());
                }
                return new Event(id, type, Kind.PAID, orderId, null, paymentId, null, null, false, product,
                        number(data, "total_amount"), null);
            }
            if ("refund.succeeded".equals(type)) {
                return new Event(id, type, Kind.REFUNDED, null, null, paymentId, null, null,
                        !data.path("is_partial").asBoolean(false), true, null, number(data, "amount"));
            }
            return new Event(id, type, Kind.IGNORED, orderId, null, paymentId, null, null, false, true);
        } catch (IOException | IllegalArgumentException exception) {
            throw Signatures.rejected();
        }
    }
}
