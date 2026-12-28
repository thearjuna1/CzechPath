package com.czechpath.api;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.czechpath.pricing.RegionalPricing;
import com.czechpath.pricing.RegionalPricingRepository;
import java.lang.reflect.Field;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(PublicApiController.class)
@AutoConfigureMockMvc(addFilters = false)
class PublicApiControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RegionalPricingRepository pricingRepository;

    @Test
    void returnsHealthStatus() throws Exception {
        mockMvc.perform(get("/api/public/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.service").value("CzechPath API"));
    }

    @Test
    void returnsActiveRegionalPricing() throws Exception {
        RegionalPricing india = newRegionalPricing();
        set(india, "regionCode", "IN");
        set(india, "currency", "INR");
        set(india, "amountMinor", 49900L);
        set(india, "displayAmount", "₹499");
        given(pricingRepository.findAllByActiveTrueOrderByRegionCodeAsc()).willReturn(List.of(india));

        mockMvc.perform(get("/api/public/pricing"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].regionCode").value("IN"))
                .andExpect(jsonPath("$[0].currency").value("INR"))
                .andExpect(jsonPath("$[0].amountMinor").value(49900))
                .andExpect(jsonPath("$[0].displayAmount").value("₹499"))
                .andExpect(jsonPath("$[0].provider").doesNotExist());
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field field = RegionalPricing.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static RegionalPricing newRegionalPricing() throws Exception {
        var constructor = RegionalPricing.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        return constructor.newInstance();
    }
}
