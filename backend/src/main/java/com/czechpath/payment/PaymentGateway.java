package com.czechpath.payment;

import java.util.function.Function;

/** One implementation per provider. Gateways talk to the provider; they never grant access themselves. */
public interface PaymentGateway {
    String provider();

    /** True only when payments are switched on and this provider is fully configured. */
    boolean available();

    Checkout createCheckout(Order order, Buyer buyer);

    /** Verifies the signature over the raw body before reading anything from it. */
    Event verify(Function<String, String> header, byte[] body);

    record Order(long id, long amountMinor, String currency) {
    }

    record Buyer(String email, String name) {
    }

    /** publicKey is only set for providers whose checkout opens in the page. */
    record Checkout(String providerOrderId, String url, String publicKey) {
    }

    enum Kind { PAID, REFUNDED, IGNORED }

    /**
     * amountMinor and currency are null when the provider's total legitimately differs from our
     * price (tax or currency conversion added by a merchant of record).
     */
    record Event(String id, String type, Kind kind, Long orderId, String providerOrderId, String providerPaymentId,
                 Long amountMinor, String currency, boolean fullRefund, boolean productMatches,
                 Long chargedMinor, Long refundedPartMinor) {
        Event(String id, String type, Kind kind, Long orderId, String providerOrderId, String providerPaymentId,
              Long amountMinor, String currency, boolean fullRefund, boolean productMatches) {
            this(id, type, kind, orderId, providerOrderId, providerPaymentId, amountMinor, currency,
                    fullRefund, productMatches, null, null);
        }
    }
}
