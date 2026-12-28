package com.marketing.aggregation.ledger.client;

/**
 * 订单派发落库：把报价优惠快照充值进优惠流水并锁定所用权益。
 */
public record RechargeCommand(
        String quoteId,
        String orderId,
        String idempotencyKey) {
}
