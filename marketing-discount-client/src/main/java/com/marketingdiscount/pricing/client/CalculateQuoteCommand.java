package com.marketingdiscount.pricing.client;

public record CalculateQuoteCommand(
        String userId,
        String productLine,
        long originalAmountCents,
        String benefitId) {
}
