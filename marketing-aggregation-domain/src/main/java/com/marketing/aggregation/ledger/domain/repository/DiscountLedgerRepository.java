package com.marketing.aggregation.ledger.domain.repository;

import com.marketing.aggregation.ledger.domain.model.DiscountLedger;
import com.marketing.aggregation.shared.domain.LedgerId;
import com.marketing.aggregation.shared.domain.OrderId;
import com.marketing.aggregation.shared.domain.QuoteId;
import java.util.Optional;

public interface DiscountLedgerRepository {

    Optional<DiscountLedger> findById(LedgerId ledgerId);

    Optional<DiscountLedger> findByOrderId(OrderId orderId);

    /**
     * 必须返回行锁保护后的最新流水；调用方负责在事务内使用。
     */
    Optional<DiscountLedger> findByOrderIdForUpdate(OrderId orderId);

    Optional<DiscountLedger> findByQuoteId(QuoteId quoteId);

    void insert(DiscountLedger ledger);

    void update(DiscountLedger ledger);
}
