package com.marketing.aggregation.ledger.client;

public record RevokeLedgerCommand(
        String orderId,
        String idempotencyKey,
        String reason) {
}
