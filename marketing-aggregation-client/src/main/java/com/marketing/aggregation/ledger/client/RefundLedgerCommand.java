package com.marketing.aggregation.ledger.client;

public record RefundLedgerCommand(
        String orderId,
        String idempotencyKey,
        String reason) {
}
