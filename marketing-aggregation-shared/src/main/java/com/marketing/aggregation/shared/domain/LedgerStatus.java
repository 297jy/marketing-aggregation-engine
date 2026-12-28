package com.marketing.aggregation.shared.domain;

/**
 * 优惠流水状态，也用作流水明细的记账类型。
 * RECHARGED：订单派发时把报价优惠落入订单流水并锁定资产；
 * REVOKED：撤销锁定；PAID：支付后核销；REFUNDED：退款后冲正并返还资产。
 */
public enum LedgerStatus {
    RECHARGED,
    REVOKED,
    PAID,
    REFUNDED
}
