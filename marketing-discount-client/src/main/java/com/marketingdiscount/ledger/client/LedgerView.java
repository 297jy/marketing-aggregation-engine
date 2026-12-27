package com.marketingdiscount.ledger.client;

import com.marketingdiscount.pricing.client.QuoteLineView;
import com.marketingdiscount.shared.domain.LedgerStatus;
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
