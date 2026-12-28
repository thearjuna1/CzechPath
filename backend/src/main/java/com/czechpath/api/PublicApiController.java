package com.czechpath.api;

import com.czechpath.pricing.RegionalPricing;
import com.czechpath.pricing.RegionalPricingRepository;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public")
public class PublicApiController {
    private final RegionalPricingRepository pricingRepository;

    public PublicApiController(RegionalPricingRepository pricingRepository) {
        this.pricingRepository = pricingRepository;
    }

    @GetMapping("/health")
    public ResponseEntity<HealthResponse> health() {
        return ResponseEntity.ok(new HealthResponse("ok", "CzechPath API"));
    }

    @GetMapping("/pricing")
    public List<PricingResponse> pricing() {
        return pricingRepository.findAllByActiveTrueOrderByRegionCodeAsc().stream()
                .map(PricingResponse::from)
                .toList();
    }

    public record HealthResponse(String status, String service) {
    }

    public record PricingResponse(String regionCode, String currency, long amountMinor,
                                  String displayAmount) {
        private static PricingResponse from(RegionalPricing pricing) {
            return new PricingResponse(pricing.getRegionCode(), pricing.getCurrency(),
                    pricing.getAmountMinor(), pricing.getDisplayAmount());
        }
    }
}
