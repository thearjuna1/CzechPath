package com.czechpath.payment;

import com.czechpath.payment.PaymentGateway.Event;
import com.czechpath.payment.PaymentGateway.Kind;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentService {
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final List<PaymentGateway> gateways;

    /** Nothing is sold while every lesson is free. */
    @org.springframework.beans.factory.annotation.Value("${czechpath.all-lessons-free:false}")
    private boolean allLessonsFree;

    public PaymentService(JdbcTemplate jdbc, TransactionTemplate transaction, List<PaymentGateway> gateways) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.gateways = gateways;
    }

    public record Option(String region, String currency, long amountMinor, String displayAmount,
                         String provider, boolean available) {
    }

    public record CheckoutResponse(long orderId, String provider, String url, String publicKey,
                                   String providerOrderId, long amountMinor, String currency) {
    }

    public List<Option> options() {
        return jdbc.query("""
                SELECT region_code,currency,amount_minor,display_amount FROM regional_pricing
                WHERE active=TRUE ORDER BY region_code
                """, (rs, row) -> {
            PaymentGateway gateway = gatewayFor(rs.getString("region_code"));
            return new Option(rs.getString("region_code"), rs.getString("currency"), rs.getLong("amount_minor"),
                    rs.getString("display_amount"), gateway.provider(), !allLessonsFree && gateway.available());
        });
    }

    public List<Map<String, Object>> orders(String email) {
        return jdbc.queryForList("""
                SELECT o.id,o.provider,o.currency,o.amount_minor amountMinor,o.status,o.created_at createdAt
                FROM payment_orders o JOIN users u ON u.id=o.user_id WHERE u.email=? ORDER BY o.id DESC LIMIT 20
                """, email);
    }

    /** The price always comes from the database; the browser only chooses the region. */
    public CheckoutResponse checkout(String email, String region, String idempotencyKey) {
        Option option = options().stream().filter(item -> item.region().equals(region)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown pricing region."));
        if (!option.available()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Checkout is not enabled yet.");
        }
        Map<String, Object> user = jdbc.queryForMap("SELECT id,display_name name FROM users WHERE email=?", email);
        long userId = ((Number) user.get("id")).longValue();
        Integer owned = jdbc.queryForObject(
                "SELECT COUNT(*) FROM access_entitlements WHERE user_id=? AND revoked_at IS NULL",
                Integer.class, userId);
        if (owned != null && owned > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You already have lifetime access.");
        }
        Timestamp now = now();
        try {
            jdbc.update("""
                    INSERT INTO payment_orders (user_id,provider,region_code,currency,amount_minor,status,
                        idempotency_key,created_at,updated_at) VALUES (?,?,?,?,?,'PENDING',?,?,?)
                    """, userId, option.provider(), region, option.currency(), option.amountMinor(),
                    idempotencyKey, now, now);
        } catch (DuplicateKeyException exception) {
            return existing(userId, idempotencyKey, region);
        }
        long orderId = jdbc.queryForObject(
                "SELECT id FROM payment_orders WHERE user_id=? AND idempotency_key=?", Long.class, userId, idempotencyKey);
        PaymentGateway gateway = gatewayFor(region);
        try {
            PaymentGateway.Checkout checkout = gateway.createCheckout(
                    new PaymentGateway.Order(orderId, option.amountMinor(), option.currency()),
                    new PaymentGateway.Buyer(email, String.valueOf(user.get("name"))));
            jdbc.update("UPDATE payment_orders SET provider_order_id=?,checkout_url=?,updated_at=? WHERE id=?",
                    checkout.providerOrderId(), checkout.url(), now(), orderId);
            return new CheckoutResponse(orderId, gateway.provider(), checkout.url(), checkout.publicKey(),
                    checkout.providerOrderId(), option.amountMinor(), option.currency());
        } catch (RuntimeException exception) {
            log.warn("{} checkout could not be created: {}", gateway.provider(), exception.getClass().getSimpleName());
            jdbc.update("UPDATE payment_orders SET status='FAILED',updated_at=? WHERE id=?", now(), orderId);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "The payment provider could not be reached. No payment was taken.");
        }
    }

    private CheckoutResponse existing(long userId, String key, String region) {
        Map<String, Object> order = jdbc.queryForMap(
                "SELECT * FROM payment_orders WHERE user_id=? AND idempotency_key=?", userId, key);
        String providerOrderId = (String) order.get("provider_order_id");
        if (!"PENDING".equals(order.get("status")) || providerOrderId == null
                || !region.equals(order.get("region_code"))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Please start the checkout again.");
        }
        PaymentGateway gateway = gatewayFor(region);
        PaymentGateway.Checkout checkout = new PaymentGateway.Checkout(providerOrderId,
                (String) order.get("checkout_url"), null);
        String publicKey = gateway instanceof RazorpayGateway razorpay ? razorpay.publicKey() : checkout.publicKey();
        return new CheckoutResponse(((Number) order.get("id")).longValue(), gateway.provider(), checkout.url(),
                publicKey, providerOrderId, ((Number) order.get("amount_minor")).longValue(),
                (String) order.get("currency"));
    }

    /**
     * The only place a purchase grants or revokes access. Each provider event is recorded once;
     * an exception rolls the record back so that the provider's retry is processed again.
     */
    public String receive(String provider, Function<String, String> header, byte[] body) {
        PaymentGateway gateway = gateways.stream().filter(item -> item.provider().equals(provider))
                .findFirst().orElseThrow();
        if (!gateway.available()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Payments are not enabled.");
        }
        Event event = gateway.verify(header, body);
        return transaction.execute(status -> {
            int added = jdbc.update("""
                    INSERT IGNORE INTO payment_events (provider,provider_event_id,event_type,outcome,received_at)
                    VALUES (?,?,?,'RECEIVED',?)
                    """, provider, event.id(), event.type(), now());
            if (added == 0) {
                return "DUPLICATE";
            }
            Map<String, Object> order = event.kind() == Kind.IGNORED ? null : findOrder(provider, event);
            String outcome = event.kind() == Kind.IGNORED ? "IGNORED" : apply(provider, event, order);
            jdbc.update("UPDATE payment_events SET outcome=?,order_id=? WHERE provider=? AND provider_event_id=?",
                    outcome, order == null ? null : order.get("id"), provider, event.id());
            return outcome;
        });
    }

    private Map<String, Object> findOrder(String provider, Event event) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT * FROM payment_orders WHERE provider=?
                  AND (id=? OR provider_order_id=? OR provider_payment_id=?) LIMIT 1 FOR UPDATE
                """, provider, event.orderId(), event.providerOrderId(), event.providerPaymentId());
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private String apply(String provider, Event event, Map<String, Object> order) {
        if (order == null) {
            // Ask the provider to retry: the matching payment event may simply not have arrived yet.
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No matching order yet.");
        }
        long orderId = ((Number) order.get("id")).longValue();
        long userId = ((Number) order.get("user_id")).longValue();
        String current = (String) order.get("status");
        if (event.kind() == Kind.PAID) {
            boolean amountWrong = event.amountMinor() != null
                    && (event.amountMinor() != ((Number) order.get("amount_minor")).longValue()
                    || !String.valueOf(order.get("currency")).equalsIgnoreCase(event.currency()));
            if (amountWrong || !event.productMatches()) {
                log.warn("Payment for order {} did not match the expected amount or product", orderId);
                return "MISMATCH";
            }
            // A late "paid" event must never undo a refund.
            if ("REFUNDED".equals(current) || "PAID".equals(current)) {
                return "ALREADY_" + current;
            }
            jdbc.update("UPDATE payment_orders SET status='PAID',provider_payment_id=?,charged_minor=?,updated_at=? "
                            + "WHERE id=?",
                    event.providerPaymentId(), event.chargedMinor(), now(), orderId);
            jdbc.update("""
                    INSERT INTO access_entitlements (user_id,entitlement_type,granted_at,source)
                    VALUES (?,'LIFETIME',?,?)
                    ON DUPLICATE KEY UPDATE revoked_at=NULL,granted_at=VALUES(granted_at)
                    """, userId, now(), provider);
            return "GRANTED";
        }
        // Several partial refunds that add up to the whole charge count as a full refund.
        if (!event.fullRefund()) {
            Long charged = (Long) order.get("charged_minor");
            if (event.refundedPartMinor() == null || charged == null) {
                return "PARTIAL_REFUND";
            }
            long refunded = ((Number) order.get("refunded_minor")).longValue() + event.refundedPartMinor();
            jdbc.update("UPDATE payment_orders SET refunded_minor=?,updated_at=? WHERE id=?", refunded, now(), orderId);
            if (refunded < charged) {
                return "PARTIAL_REFUND";
            }
        }
        jdbc.update("UPDATE payment_orders SET status='REFUNDED',provider_payment_id=?,updated_at=? WHERE id=?",
                event.providerPaymentId(), now(), orderId);
        jdbc.update("""
                UPDATE access_entitlements SET revoked_at=? WHERE user_id=? AND source=? AND revoked_at IS NULL
                  AND NOT EXISTS (SELECT 1 FROM payment_orders
                                  WHERE user_id=? AND provider=? AND status='PAID')
                """, now(), userId, provider, userId, provider);
        return "REVOKED";
    }

    private PaymentGateway gatewayFor(String region) {
        String provider = "IN".equals(region) ? "RAZORPAY" : "DODO";
        return gateways.stream().filter(item -> item.provider().equals(provider)).findFirst().orElseThrow();
    }

    private static Timestamp now() {
        return Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC));
    }
}
