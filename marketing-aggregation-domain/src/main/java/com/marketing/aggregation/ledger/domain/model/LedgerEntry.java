package com.marketing.aggregation.ledger.domain.model;

import com.marketing.aggregation.shared.domain.IdempotencyKey;
import com.marketing.aggregation.shared.domain.LedgerStatus;
import java.time.Instant;
import java.util.Objects;

/**
 * 一条不可变流水明细。sequence 从 1 开始，重复请求不会生成第二条。
 */
public record LedgerEntry(
        int sequence,
        LedgerStatus type,
        IdempotencyKey idempotencyKey,
        String reason,
        Instant occurredAt) {

    public LedgerEntry {
        if (sequence < 1) {
            throw new IllegalArgumentException("sequence must start at 1");
        }
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
