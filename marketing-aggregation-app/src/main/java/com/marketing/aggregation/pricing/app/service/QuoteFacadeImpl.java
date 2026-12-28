package com.marketing.aggregation.pricing.app.service;

import com.marketing.aggregation.pricing.app.command.CalculateQuoteCmdExe;
import com.marketing.aggregation.pricing.app.query.GetQuoteQryExe;
import com.marketing.aggregation.pricing.app.query.ListCheckoutBenefitsQryExe;
import com.marketing.aggregation.pricing.client.CalculateQuoteCommand;
import com.marketing.aggregation.pricing.client.CheckoutBenefitView;
import com.marketing.aggregation.pricing.client.CheckoutBenefitsQuery;
import com.marketing.aggregation.pricing.client.QuoteFacade;
import com.marketing.aggregation.pricing.client.QuoteView;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class QuoteFacadeImpl implements QuoteFacade {

    private final CalculateQuoteCmdExe calculateQuote;
    private final GetQuoteQryExe getQuote;
    private final ListCheckoutBenefitsQryExe listCheckoutBenefits;

    public QuoteFacadeImpl(
            CalculateQuoteCmdExe calculateQuote,
            GetQuoteQryExe getQuote,
            ListCheckoutBenefitsQryExe listCheckoutBenefits) {
        this.calculateQuote = calculateQuote;
        this.getQuote = getQuote;
        this.listCheckoutBenefits = listCheckoutBenefits;
    }

    @Override
    public QuoteView calculateQuote(CalculateQuoteCommand command) {
        return calculateQuote.execute(command);
    }

    @Override
    public QuoteView getQuote(String quoteId) {
        return getQuote.execute(quoteId);
    }

    @Override
    public List<CheckoutBenefitView> listCheckoutBenefits(CheckoutBenefitsQuery query) {
        return listCheckoutBenefits.execute(query);
    }
}
