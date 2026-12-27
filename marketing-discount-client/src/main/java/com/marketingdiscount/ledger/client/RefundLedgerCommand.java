package com.marketingdiscount.ledger.client;

public record RefundLedgerCommand(
        String orderId,
        String idempotencyKey,
        String reason) {
}
