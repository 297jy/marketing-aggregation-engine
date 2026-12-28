package com.marketing.aggregation.ledger.app.service;

import com.marketing.aggregation.ledger.app.command.PayDiscountCmdExe;
import com.marketing.aggregation.ledger.app.command.RechargeDiscountCmdExe;
import com.marketing.aggregation.ledger.app.command.RefundDiscountCmdExe;
import com.marketing.aggregation.ledger.app.command.RevokeDiscountCmdExe;
import com.marketing.aggregation.ledger.app.query.GetDiscountLedgerQryExe;
import com.marketing.aggregation.ledger.client.DiscountLedgerFacade;
import com.marketing.aggregation.ledger.client.LedgerView;
import com.marketing.aggregation.ledger.client.PayLedgerCommand;
import com.marketing.aggregation.ledger.client.RechargeCommand;
import com.marketing.aggregation.ledger.client.RefundLedgerCommand;
import com.marketing.aggregation.ledger.client.RevokeLedgerCommand;
import org.springframework.stereotype.Service;

@Service
public class DiscountLedgerFacadeImpl implements DiscountLedgerFacade {

    private final RechargeDiscountCmdExe recharge;
    private final RevokeDiscountCmdExe revoke;
    private final PayDiscountCmdExe pay;
    private final RefundDiscountCmdExe refund;
    private final GetDiscountLedgerQryExe getLedger;

    public DiscountLedgerFacadeImpl(
            RechargeDiscountCmdExe recharge,
            RevokeDiscountCmdExe revoke,
            PayDiscountCmdExe pay,
            RefundDiscountCmdExe refund,
            GetDiscountLedgerQryExe getLedger) {
        this.recharge = recharge;
        this.revoke = revoke;
        this.pay = pay;
        this.refund = refund;
        this.getLedger = getLedger;
    }

    @Override
    public LedgerView recharge(RechargeCommand command) {
        return recharge.execute(command);
    }

    @Override
    public LedgerView revoke(RevokeLedgerCommand command) {
        return revoke.execute(command);
    }

    @Override
    public LedgerView pay(PayLedgerCommand command) {
        return pay.execute(command);
    }

    @Override
    public LedgerView refund(RefundLedgerCommand command) {
        return refund.execute(command);
    }

    @Override
    public LedgerView getLedger(String orderId) {
        return getLedger.execute(orderId);
    }
}
