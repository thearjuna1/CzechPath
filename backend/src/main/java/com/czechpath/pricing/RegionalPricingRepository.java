package com.czechpath.pricing;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegionalPricingRepository extends JpaRepository<RegionalPricing, String> {
    List<RegionalPricing> findAllByActiveTrueOrderByRegionCodeAsc();
}
