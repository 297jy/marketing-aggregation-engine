package com.marketing.aggregation.ledger.app.command;

import com.marketing.aggregation.asset.client.AssetFacade;
import com.marketing.aggregation.ledger.app.LedgerAssembler;
import com.marketing.aggregation.ledger.client.LedgerView;
import com.marketing.aggregation.ledger.client.RechargeCommand;
import com.marketing.aggregation.ledger.domain.model.DiscountLedger;
import com.marketing.aggregation.ledger.domain.repository.DiscountLedgerRepository;
import com.marketing.aggregation.pricing.domain.model.AppliedDiscount;
import com.marketing.aggregation.pricing.domain.model.DiscountQuote;
import com.marketing.aggregation.pricing.domain.repository.DiscountQuoteRepository;
import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.ErrorCode;
import com.marketing.aggregation.shared.domain.IdempotencyKey;
import com.marketing.aggregation.shared.domain.OrderId;
import com.marketing.aggregation.shared.domain.QuoteId;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 查询报价 -> 订单派发时充值：固化优惠快照、锁定券/卡并创建优惠流水。
 */
@Service
public class RechargeDiscountCmdExe {

    private final DiscountLedgerRepository ledgers;
    private final DiscountQuoteRepository quotes;
    private final AssetFacade assets;
    private final Clock clock;

    public RechargeDiscountCmdExe(
            DiscountLedgerRepository ledgers,
            DiscountQuoteRepository quotes,
            AssetFacade assets,
            Clock clock) {
        this.ledgers = ledgers;
        this.quotes = quotes;
        this.assets = assets;
        this.clock = clock;
    }

    @Transactional
    public LedgerView execute(RechargeCommand command) {
        QuoteId quoteId = QuoteId.of(command.quoteId());
        OrderId orderId = OrderId.of(command.orderId());
        IdempotencyKey key = IdempotencyKey.of(command.idempotencyKey());
        Instant now = clock.instant();

        Optional<DiscountLedger> existing = ledgers.findByOrderId(orderId);
        if (existing.isPresent()) {
            DiscountLedger ledger = existing.get();
            if (ledger.getQuoteId().equals(quoteId)
                    && ledger.getEntries().getFirst().idempotencyKey().equals(key)) {
                return LedgerAssembler.toView(ledger);
            }
            throw new BusinessException(ErrorCode.ORDER_ALREADY_RECHARGED,
                    "order already has a discount ledger with different quote or idempotency key: "
                            + orderId.value());
        }
        if (ledgers.findByQuoteId(quoteId).isPresent()) {
            throw new BusinessException(ErrorCode.QUOTE_ALREADY_RECHARGED,
                    "quote was already recharged by another order: " + quoteId.value());
        }

        DiscountQuote quote = quotes.findById(quoteId)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.QUOTE_NOT_FOUND, "quote not found: " + quoteId.value()));
        DiscountLedger ledger = DiscountLedger.recharge(quote, orderId, key, now);
        lockBenefits(ledger);
        ledgers.insert(ledger);
        return LedgerAssembler.toView(ledger);
    }

    private void lockBenefits(DiscountLedger ledger) {
        for (AppliedDiscount applied : ledger.getAppliedDiscounts()) {
            assets.lockAsset(
                    applied.assetId().value(),
                    ledger.getUserId().value(),
                    ledger.getQuoteId().value());
        }
    }
}
