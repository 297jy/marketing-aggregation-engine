package com.marketingdiscount.pricing.app.command;

import com.marketingdiscount.asset.client.AssetFacade;
import com.marketingdiscount.asset.client.AssetView;
import com.marketingdiscount.pricing.app.PricingAssembler;
import com.marketingdiscount.pricing.client.CalculateQuoteCommand;
import com.marketingdiscount.pricing.client.QuoteView;
import com.marketingdiscount.pricing.domain.model.DiscountQuote;
import com.marketingdiscount.pricing.domain.model.PricingBenefit;
import com.marketingdiscount.pricing.domain.repository.DiscountQuoteRepository;
import com.marketingdiscount.pricing.domain.service.DiscountPricingService;
import com.marketingdiscount.shared.domain.BusinessException;
import com.marketingdiscount.shared.domain.ErrorCode;
import com.marketingdiscount.shared.domain.Money;
import com.marketingdiscount.shared.domain.UserId;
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
            @Value("${marketing-discount.quote.ttl:PT15M}") Duration quoteTtl) {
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
