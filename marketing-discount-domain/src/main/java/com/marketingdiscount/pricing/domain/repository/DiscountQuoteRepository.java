package com.marketingdiscount.pricing.domain.repository;

import com.marketingdiscount.pricing.domain.model.DiscountQuote;
import com.marketingdiscount.shared.domain.QuoteId;
import java.util.Optional;

public interface DiscountQuoteRepository {

    Optional<DiscountQuote> findById(QuoteId quoteId);

    void insert(DiscountQuote quote);
}
