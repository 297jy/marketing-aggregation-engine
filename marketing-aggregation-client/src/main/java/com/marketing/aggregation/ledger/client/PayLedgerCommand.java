package com.marketing.aggregation.ledger.client;

public record PayLedgerCommand(
        String orderId,
        String idempotencyKey) {
}
