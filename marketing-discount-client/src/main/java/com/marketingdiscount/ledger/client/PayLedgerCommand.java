package com.marketingdiscount.ledger.client;

public record PayLedgerCommand(
        String orderId,
        String idempotencyKey) {
}
