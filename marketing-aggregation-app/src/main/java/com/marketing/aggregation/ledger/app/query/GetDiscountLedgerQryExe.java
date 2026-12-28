package com.marketing.aggregation.ledger.app.query;

import com.marketing.aggregation.ledger.app.LedgerAssembler;
import com.marketing.aggregation.ledger.client.LedgerView;
import com.marketing.aggregation.ledger.domain.model.DiscountLedger;
import com.marketing.aggregation.ledger.domain.repository.DiscountLedgerRepository;
import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.ErrorCode;
import com.marketing.aggregation.shared.domain.OrderId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GetDiscountLedgerQryExe {

    private final DiscountLedgerRepository ledgers;

    public GetDiscountLedgerQryExe(DiscountLedgerRepository ledgers) {
        this.ledgers = ledgers;
    }

    @Transactional(readOnly = true)
    public LedgerView execute(String orderId) {
        OrderId id = OrderId.of(orderId);
        DiscountLedger ledger = ledgers.findByOrderId(id)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.LEDGER_NOT_FOUND, "discount ledger not found for order: " + id.value()));
        return LedgerAssembler.toView(ledger);
    }
}
