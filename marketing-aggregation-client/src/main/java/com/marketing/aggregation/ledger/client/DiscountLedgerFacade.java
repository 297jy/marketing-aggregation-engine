package com.marketing.aggregation.ledger.client;

/**
 * 优惠流水对外用例。金额只来自已充值时的报价快照，后续操作不会重新选券或重新计算优惠。
 */
public interface DiscountLedgerFacade {

    LedgerView recharge(RechargeCommand command);

    LedgerView revoke(RevokeLedgerCommand command);

    LedgerView pay(PayLedgerCommand command);

    LedgerView refund(RefundLedgerCommand command);

    LedgerView getLedger(String orderId);
}
