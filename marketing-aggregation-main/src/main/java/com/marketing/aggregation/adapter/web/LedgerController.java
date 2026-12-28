package com.marketing.aggregation.adapter.web;

import com.marketing.aggregation.adapter.web.Requests.LedgerActionRequest;
import com.marketing.aggregation.adapter.web.Requests.RechargeRequest;
import com.marketing.aggregation.ledger.client.DiscountLedgerFacade;
import com.marketing.aggregation.ledger.client.LedgerView;
import com.marketing.aggregation.ledger.client.PayLedgerCommand;
import com.marketing.aggregation.ledger.client.RechargeCommand;
import com.marketing.aggregation.ledger.client.RefundLedgerCommand;
import com.marketing.aggregation.ledger.client.RevokeLedgerCommand;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 优惠流水生命周期入口：查询报价 → 充值（订单派发落库）→ 撤销 / 支付 → 退款。
 */
@RestController
@RequestMapping("/api/v1/discount-ledgers")
public class LedgerController {

    private final DiscountLedgerFacade ledgers;

    public LedgerController(DiscountLedgerFacade ledgers) {
        this.ledgers = ledgers;
    }

    @PostMapping("/recharge")
    @ResponseStatus(HttpStatus.CREATED)
    public LedgerView recharge(@Valid @RequestBody RechargeRequest request) {
        return ledgers.recharge(new RechargeCommand(
                request.quoteId(), request.orderId(), request.idempotencyKey()));
    }

    @GetMapping("/{orderId}")
    public LedgerView getLedger(@PathVariable String orderId) {
        return ledgers.getLedger(orderId);
    }

    @PostMapping("/{orderId}/revoke")
    public LedgerView revoke(@PathVariable String orderId, @Valid @RequestBody LedgerActionRequest request) {
        return ledgers.revoke(new RevokeLedgerCommand(
                orderId, request.idempotencyKey(), request.reason()));
    }

    @PostMapping("/{orderId}/pay")
    public LedgerView pay(@PathVariable String orderId, @Valid @RequestBody LedgerActionRequest request) {
        return ledgers.pay(new PayLedgerCommand(orderId, request.idempotencyKey()));
    }

    @PostMapping("/{orderId}/refund")
    public LedgerView refund(@PathVariable String orderId, @Valid @RequestBody LedgerActionRequest request) {
        return ledgers.refund(new RefundLedgerCommand(
                orderId, request.idempotencyKey(), request.reason()));
    }
}
