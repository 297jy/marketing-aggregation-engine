package com.marketing.aggregation.pricing.client;

public record CalculateQuoteCommand(
        String userId,
        String productLine,
        long originalAmountCents,
        String benefitId) {
}
