package com.marketing.aggregation.pricing.app.query;

import com.marketing.aggregation.pricing.app.PricingAssembler;
import com.marketing.aggregation.pricing.client.QuoteView;
import com.marketing.aggregation.pricing.domain.model.DiscountQuote;
import com.marketing.aggregation.pricing.domain.repository.DiscountQuoteRepository;
import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.ErrorCode;
import com.marketing.aggregation.shared.domain.QuoteId;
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
