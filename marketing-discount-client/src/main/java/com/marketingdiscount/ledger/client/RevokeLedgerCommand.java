package com.marketingdiscount.ledger.client;

public record RevokeLedgerCommand(
        String orderId,
        String idempotencyKey,
        String reason) {
}
