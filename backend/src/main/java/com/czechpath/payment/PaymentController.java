package com.czechpath.payment;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {
    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    public record CheckoutRequest(@NotBlank String region,
                                  @NotBlank @Pattern(regexp = "[A-Za-z0-9-]{16,64}") String idempotencyKey) {
    }

    @GetMapping("/options")
    public List<PaymentService.Option> options() {
        return service.options();
    }

    @GetMapping("/orders")
    public List<Map<String, Object>> orders(Authentication authentication) {
        return service.orders(authentication.getName());
    }

    @PostMapping("/checkout")
    public PaymentService.CheckoutResponse checkout(@Valid @RequestBody CheckoutRequest request,
                                                    Authentication authentication) {
        return service.checkout(authentication.getName(), request.region(), request.idempotencyKey());
    }

    /** The body is taken as raw bytes because signatures cover exactly what was sent. */
    @PostMapping("/webhooks/razorpay")
    public Map<String, String> razorpay(@RequestBody byte[] body, HttpServletRequest request) {
        return Map.of("outcome", service.receive("RAZORPAY", request::getHeader, body));
    }

    @PostMapping("/webhooks/dodo")
    public Map<String, String> dodo(@RequestBody byte[] body, HttpServletRequest request) {
        return Map.of("outcome", service.receive("DODO", request::getHeader, body));
    }
}
