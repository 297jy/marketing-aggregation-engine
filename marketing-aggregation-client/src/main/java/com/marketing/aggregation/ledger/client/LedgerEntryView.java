package com.marketing.aggregation.ledger.client;

import com.marketing.aggregation.shared.domain.LedgerStatus;
import java.time.Instant;

public record LedgerEntryView(
        int sequence,
        LedgerStatus type,
        String reason,
        Instant occurredAt) {
}
