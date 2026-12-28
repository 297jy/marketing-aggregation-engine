package com.marketing.aggregation.pricing.client;

import java.util.List;

public interface QuoteFacade {

    QuoteView calculateQuote(CalculateQuoteCommand command);

    QuoteView getQuote(String quoteId);

    List<CheckoutBenefitView> listCheckoutBenefits(CheckoutBenefitsQuery query);
}
