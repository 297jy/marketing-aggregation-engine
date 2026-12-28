package com.marketing.aggregation.adapter.web;

import com.marketing.aggregation.adapter.web.Requests.CalculateQuoteRequest;
import com.marketing.aggregation.pricing.client.CalculateQuoteCommand;
import com.marketing.aggregation.pricing.client.CheckoutBenefitView;
import com.marketing.aggregation.pricing.client.CheckoutBenefitsQuery;
import com.marketing.aggregation.pricing.client.QuoteFacade;
import com.marketing.aggregation.pricing.client.QuoteView;
import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.ErrorCode;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/pricing")
public class PricingController {

    private final QuoteFacade quotes;

    public PricingController(QuoteFacade quotes) {
        this.quotes = quotes;
    }

    /**
     * 打车/结算前询价：返回固化优惠明细的报价快照，不锁定用户的券或卡。
     */
    @PostMapping("/quotes")
    @ResponseStatus(HttpStatus.CREATED)
    public QuoteView calculateQuote(@Valid @RequestBody CalculateQuoteRequest request) {
        return quotes.calculateQuote(new CalculateQuoteCommand(
                request.userId(),
                request.productLine(),
                request.originalAmountCents(),
                request.benefitId()));
    }

    @GetMapping("/quotes/{quoteId}")
    public QuoteView getQuote(@PathVariable String quoteId) {
        return quotes.getQuote(quoteId);
    }

    /**
     * 结算页券/卡列表：可用权益在前、按预计优惠倒序；不可用权益带原因码。
     */
    @GetMapping("/checkout-benefits")
    public List<CheckoutBenefitView> listCheckoutBenefits(
            @RequestParam String userId,
            @RequestParam String productLine,
            @RequestParam long originalAmountCents) {
        if (originalAmountCents <= 0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "originalAmountCents must be positive");
        }
        return quotes.listCheckoutBenefits(new CheckoutBenefitsQuery(userId, productLine, originalAmountCents));
    }
}
