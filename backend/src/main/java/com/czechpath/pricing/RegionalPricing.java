package com.czechpath.pricing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "regional_pricing")
public class RegionalPricing {
    @Id
    @Column(name = "region_code", length = 10)
    private String regionCode;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    @Column(name = "display_amount", nullable = false, length = 32)
    private String displayAmount;

    @Column(name = "active", nullable = false)
    private boolean active;

    protected RegionalPricing() {
    }

    public String getRegionCode() {
        return regionCode;
    }

    public String getCurrency() {
        return currency;
    }

    public long getAmountMinor() {
        return amountMinor;
    }

    public String getDisplayAmount() {
        return displayAmount;
    }

}
