package com.marketing.aggregation.pricing.domain.repository;

import com.marketing.aggregation.pricing.domain.model.DiscountQuote;
import com.marketing.aggregation.shared.domain.QuoteId;
import java.util.Optional;

public interface DiscountQuoteRepository {

    Optional<DiscountQuote> findById(QuoteId quoteId);

    void insert(DiscountQuote quote);
}
