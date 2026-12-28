package com.marketing.aggregation.ledger.app;

import com.marketing.aggregation.ledger.client.LedgerEntryView;
import com.marketing.aggregation.ledger.client.LedgerView;
import com.marketing.aggregation.ledger.domain.model.DiscountLedger;
import com.marketing.aggregation.pricing.app.PricingAssembler;

public final class LedgerAssembler {

    private LedgerAssembler() {
    }

    public static LedgerView toView(DiscountLedger ledger) {
        return new LedgerView(
                ledger.getId().value(),
                ledger.getOrderId().value(),
                ledger.getQuoteId().value(),
                ledger.getUserId().value(),
                ledger.getProductLine(),
                ledger.getOriginalAmount().cents(),
                ledger.getDiscountAmount().cents(),
                ledger.getPayableAmount().cents(),
                ledger.getAppliedDiscounts().stream().map(PricingAssembler::toLineView).toList(),
                ledger.getStatus(),
                ledger.getEntries().stream()
                        .map(entry -> new LedgerEntryView(
                                entry.sequence(), entry.type(), entry.reason(), entry.occurredAt()))
                        .toList(),
                ledger.getCreatedAt(),
                ledger.getUpdatedAt());
    }
}
