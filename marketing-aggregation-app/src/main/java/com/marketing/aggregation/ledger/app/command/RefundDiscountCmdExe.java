package com.marketing.aggregation.ledger.app.command;

import com.marketing.aggregation.asset.client.AssetFacade;
import com.marketing.aggregation.ledger.app.LedgerAssembler;
import com.marketing.aggregation.ledger.client.LedgerView;
import com.marketing.aggregation.ledger.client.RefundLedgerCommand;
import com.marketing.aggregation.ledger.domain.model.DiscountLedger;
import com.marketing.aggregation.ledger.domain.repository.DiscountLedgerRepository;
import com.marketing.aggregation.pricing.domain.model.AppliedDiscount;
import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.ErrorCode;
import com.marketing.aggregation.shared.domain.IdempotencyKey;
import com.marketing.aggregation.shared.domain.OrderId;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 整单退款：冲正已支付流水，并按券当时是否仍有效返还权益（有效则 AVAILABLE，已过期则 EXPIRED）。
 */
@Service
public class RefundDiscountCmdExe {

    private final DiscountLedgerRepository ledgers;
    private final AssetFacade assets;
    private final Clock clock;

    public RefundDiscountCmdExe(DiscountLedgerRepository ledgers, AssetFacade assets, Clock clock) {
        this.ledgers = ledgers;
        this.assets = assets;
        this.clock = clock;
    }

    @Transactional
    public LedgerView execute(RefundLedgerCommand command) {
        OrderId orderId = OrderId.of(command.orderId());
        IdempotencyKey key = IdempotencyKey.of(command.idempotencyKey());
        Instant now = clock.instant();
        DiscountLedger ledger = ledgers.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.LEDGER_NOT_FOUND, "discount ledger not found for order: " + orderId.value()));
        boolean changed = ledger.refund(key, command.reason(), now);
        if (changed) {
            for (AppliedDiscount applied : ledger.getAppliedDiscounts()) {
                assets.restoreAsset(
                        applied.assetId().value(),
                        ledger.getUserId().value(),
                        ledger.getQuoteId().value());
            }
            ledgers.update(ledger);
        }
        return LedgerAssembler.toView(ledger);
    }
}
