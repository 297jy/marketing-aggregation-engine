package com.marketingdiscount.pricing.app.query;

import com.marketingdiscount.pricing.app.PricingAssembler;
import com.marketingdiscount.pricing.client.QuoteView;
import com.marketingdiscount.pricing.domain.model.DiscountQuote;
import com.marketingdiscount.pricing.domain.repository.DiscountQuoteRepository;
import com.marketingdiscount.shared.domain.BusinessException;
import com.marketingdiscount.shared.domain.ErrorCode;
import com.marketingdiscount.shared.domain.QuoteId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GetQuoteQryExe {

    private final DiscountQuoteRepository quotes;

    public GetQuoteQryExe(DiscountQuoteRepository quotes) {
        this.quotes = quotes;
    }

    @Transactional(readOnly = true)
    public QuoteView execute(String quoteId) {
        QuoteId id = QuoteId.of(quoteId);
        DiscountQuote quote = quotes.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.QUOTE_NOT_FOUND, "quote not found: " + quoteId));
        return PricingAssembler.toView(quote);
    }
}
