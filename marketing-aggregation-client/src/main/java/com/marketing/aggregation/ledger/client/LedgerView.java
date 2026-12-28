package com.marketing.aggregation.ledger.client;

import com.marketing.aggregation.pricing.client.QuoteLineView;
import com.marketing.aggregation.shared.domain.LedgerStatus;
import java.time.Instant;
import java.util.List;

public record LedgerView(
        String ledgerId,
        String orderId,
        String quoteId,
        String userId,
        String productLine,
        long originalAmountCents,
        long discountAmountCents,
        long payableAmountCents,
        List<QuoteLineView> appliedDiscounts,
        LedgerStatus status,
        List<LedgerEntryView> entries,
        Instant createdAt,
        Instant updatedAt) {
}
