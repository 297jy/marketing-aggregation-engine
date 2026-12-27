package com.marketingdiscount.pricing.client;

public record CheckoutBenefitsQuery(
        String userId,
        String productLine,
        long originalAmountCents) {
}
