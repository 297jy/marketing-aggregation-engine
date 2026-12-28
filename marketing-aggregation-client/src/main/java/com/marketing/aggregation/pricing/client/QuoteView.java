package com.marketing.aggregation.pricing.client;

import java.time.Instant;
import java.util.List;

/**
 * 不可变报价读数。价格均为分；报价过期后只能重新询价，不能直接充值。
 */
public record QuoteView(
        String quoteId,
        String userId,
        String productLine,
        long originalAmountCents,
        long discountAmountCents,
        long payableAmountCents,
        List<QuoteLineView> appliedDiscounts,
        Instant calculatedAt,
        Instant expiresAt) {
}
