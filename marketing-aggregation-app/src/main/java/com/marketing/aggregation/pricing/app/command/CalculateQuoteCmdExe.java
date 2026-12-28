package com.marketing.aggregation.pricing.app.command;

import com.marketing.aggregation.asset.client.AssetFacade;
import com.marketing.aggregation.asset.client.AssetView;
import com.marketing.aggregation.pricing.app.PricingAssembler;
import com.marketing.aggregation.pricing.client.CalculateQuoteCommand;
import com.marketing.aggregation.pricing.client.QuoteView;
import com.marketing.aggregation.pricing.domain.model.DiscountQuote;
import com.marketing.aggregation.pricing.domain.model.PricingBenefit;
import com.marketing.aggregation.pricing.domain.repository.DiscountQuoteRepository;
import com.marketing.aggregation.pricing.domain.service.DiscountPricingService;
import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.ErrorCode;
import com.marketing.aggregation.shared.domain.Money;
import com.marketing.aggregation.shared.domain.UserId;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CalculateQuoteCmdExe {

    private final DiscountPricingService pricing;
    private final DiscountQuoteRepository quotes;
    private final AssetFacade assets;
    private final Clock clock;
    private final Duration quoteTtl;

    public CalculateQuoteCmdExe(
            DiscountPricingService pricing,
            DiscountQuoteRepository quotes,
            AssetFacade assets,
            Clock clock,
            @Value("${marketing.aggregation.quote.ttl:PT15M}") Duration quoteTtl) {
        this.pricing = pricing;
        this.quotes = quotes;
        this.assets = assets;
        this.clock = clock;
        this.quoteTtl = quoteTtl;
    }

    @Transactional
    public QuoteView execute(CalculateQuoteCommand command) {
        if (command.originalAmountCents() <= 0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "originalAmountCents must be positive");
        }
        UserId userId = UserId.of(command.userId());
        List<AssetView> assetViews = assets.listAssets(userId.value(), null, null);
        List<PricingBenefit> candidates = assetViews.stream()
                .map(PricingAssembler::toPricingBenefit)
                .toList();
        DiscountQuote quote = pricing.calculate(
                userId,
                command.productLine(),
                Money.ofCents(command.originalAmountCents()),
                command.benefitId(),
                candidates,
                clock.instant(),
                quoteTtl);
        quotes.insert(quote);
        return PricingAssembler.toView(quote);
    }
}
