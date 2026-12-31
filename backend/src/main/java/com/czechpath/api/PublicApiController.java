package com.czechpath.api;

import com.czechpath.pricing.RegionalPricing;
import com.czechpath.pricing.RegionalPricingRepository;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public")
public class PublicApiController {
    private final RegionalPricingRepository pricingRepository;

    private final SiteResponse site;

    public PublicApiController(RegionalPricingRepository pricingRepository,
                               @Value("${czechpath.site.operator-name:}") String operatorName,
                               @Value("${czechpath.site.contact-email:}") String contactEmail,
                               @Value("${czechpath.site.refund-days:}") String refundDays,
                               @Value("${czechpath.all-lessons-free:false}") boolean allLessonsFree) {
        this.pricingRepository = pricingRepository;
        this.site = new SiteResponse(operatorName.trim(), contactEmail.trim(),
                refundDays.trim().matches("[0-9]{1,3}") ? Integer.valueOf(refundDays.trim()) : null, allLessonsFree);
    }

    @GetMapping("/health")
    public ResponseEntity<HealthResponse> health() {
        return ResponseEntity.ok(new HealthResponse("ok", "CzechPath API"));
    }

    /** Who runs this site, shown on the policy pages. Blank until the operator sets it. */
    @GetMapping("/site")
    public SiteResponse site() {
        return site;
    }

    public record SiteResponse(String operatorName, String contactEmail, Integer refundDays, boolean allLessonsFree) {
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
