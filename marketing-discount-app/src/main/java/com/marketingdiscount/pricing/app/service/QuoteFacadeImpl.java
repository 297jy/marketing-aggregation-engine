package com.marketingdiscount.pricing.app.service;

import com.marketingdiscount.pricing.app.command.CalculateQuoteCmdExe;
import com.marketingdiscount.pricing.app.query.GetQuoteQryExe;
import com.marketingdiscount.pricing.app.query.ListCheckoutBenefitsQryExe;
import com.marketingdiscount.pricing.client.CalculateQuoteCommand;
import com.marketingdiscount.pricing.client.CheckoutBenefitView;
import com.marketingdiscount.pricing.client.CheckoutBenefitsQuery;
import com.marketingdiscount.pricing.client.QuoteFacade;
import com.marketingdiscount.pricing.client.QuoteView;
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
