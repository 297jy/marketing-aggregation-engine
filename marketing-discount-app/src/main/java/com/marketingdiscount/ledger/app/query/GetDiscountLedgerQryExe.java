package com.marketingdiscount.ledger.app.query;

import com.marketingdiscount.ledger.app.LedgerAssembler;
import com.marketingdiscount.ledger.client.LedgerView;
import com.marketingdiscount.ledger.domain.model.DiscountLedger;
import com.marketingdiscount.ledger.domain.repository.DiscountLedgerRepository;
import com.marketingdiscount.shared.domain.BusinessException;
import com.marketingdiscount.shared.domain.ErrorCode;
import com.marketingdiscount.shared.domain.OrderId;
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
