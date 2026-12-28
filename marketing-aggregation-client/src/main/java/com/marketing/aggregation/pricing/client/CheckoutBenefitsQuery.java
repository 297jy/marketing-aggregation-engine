package com.marketing.aggregation.pricing.client;

public record CheckoutBenefitsQuery(
        String userId,
        String productLine,
        long originalAmountCents) {
}
