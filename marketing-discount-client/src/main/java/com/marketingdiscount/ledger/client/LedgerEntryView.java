package com.marketingdiscount.ledger.client;

import com.marketingdiscount.shared.domain.LedgerStatus;
import java.time.Instant;

public record LedgerEntryView(
        int sequence,
        LedgerStatus type,
        String reason,
        Instant occurredAt) {
}
