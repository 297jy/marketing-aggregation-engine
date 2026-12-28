package com.marketing.aggregation.shared.infrastructure.config;

import com.marketing.aggregation.pricing.domain.service.DiscountPricingService;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DiscountEngineConfiguration {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    /**
     * 无状态领域服务，不依赖 Spring；由基础设施层显式装配为 Bean。
     */
    @Bean
    public DiscountPricingService discountPricingService() {
        return new DiscountPricingService();
    }
}
