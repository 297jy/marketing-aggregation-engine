package com.marketingdiscount.ledger.app.command;

import com.marketingdiscount.asset.client.AssetFacade;
import com.marketingdiscount.ledger.app.LedgerAssembler;
import com.marketingdiscount.ledger.client.LedgerView;
import com.marketingdiscount.ledger.client.RevokeLedgerCommand;
import com.marketingdiscount.ledger.domain.model.DiscountLedger;
import com.marketingdiscount.ledger.domain.repository.DiscountLedgerRepository;
import com.marketingdiscount.pricing.domain.model.AppliedDiscount;
import com.marketingdiscount.shared.domain.BusinessException;
import com.marketingdiscount.shared.domain.ErrorCode;
import com.marketingdiscount.shared.domain.IdempotencyKey;
import com.marketingdiscount.shared.domain.OrderId;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 撤销已充值但未支付的订单优惠，释放锁定的券/卡。
 */
@Service
public class RevokeDiscountCmdExe {

    private final DiscountLedgerRepository ledgers;
    private final AssetFacade assets;
    private final Clock clock;

    public RevokeDiscountCmdExe(DiscountLedgerRepository ledgers, AssetFacade assets, Clock clock) {
        this.ledgers = ledgers;
        this.assets = assets;
        this.clock = clock;
    }

    @Transactional
    public LedgerView execute(RevokeLedgerCommand command) {
        OrderId orderId = OrderId.of(command.orderId());
        IdempotencyKey key = IdempotencyKey.of(command.idempotencyKey());
        Instant now = clock.instant();
        DiscountLedger ledger = ledgers.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.LEDGER_NOT_FOUND, "discount ledger not found for order: " + orderId.value()));
        boolean changed = ledger.revoke(key, command.reason(), now);
        if (changed) {
            for (AppliedDiscount applied : ledger.getAppliedDiscounts()) {
                assets.releaseAsset(
                        applied.assetId().value(),
                        ledger.getUserId().value(),
                        ledger.getQuoteId().value());
            }
            ledgers.update(ledger);
        }
        return LedgerAssembler.toView(ledger);
    }
}
