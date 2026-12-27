package com.marketingdiscount.pricing.app.query;

import com.marketingdiscount.asset.client.AssetFacade;
import com.marketingdiscount.asset.client.AssetView;
import com.marketingdiscount.pricing.app.PricingAssembler;
import com.marketingdiscount.pricing.client.CheckoutBenefitView;
import com.marketingdiscount.pricing.client.CheckoutBenefitsQuery;
import com.marketingdiscount.pricing.domain.model.BenefitEvaluation;
import com.marketingdiscount.pricing.domain.model.PricingBenefit;
import com.marketingdiscount.pricing.domain.service.DiscountPricingService;
import com.marketingdiscount.shared.domain.BusinessException;
import com.marketingdiscount.shared.domain.ErrorCode;
import com.marketingdiscount.shared.domain.Ids;
import com.marketingdiscount.shared.domain.Money;
import com.marketingdiscount.shared.domain.UserId;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 结算页权益列表：不预先落报价，只评估每个券/卡并返回可用状态、原因码和预计优惠。
 */
@Service
public class ListCheckoutBenefitsQryExe {

    private final DiscountPricingService pricing;
    private final AssetFacade assets;
    private final Clock clock;

    public ListCheckoutBenefitsQryExe(DiscountPricingService pricing, AssetFacade assets, Clock clock) {
        this.pricing = pricing;
        this.assets = assets;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<CheckoutBenefitView> execute(CheckoutBenefitsQuery query) {
        if (query.originalAmountCents() <= 0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "originalAmountCents must be positive");
        }
        UserId userId = UserId.of(query.userId());
        String productLine = Ids.requireText(query.productLine(), "productLine", 64);
        Instant now = clock.instant();
        List<AssetView> assetViews = assets.listAssets(userId.value(), null, null);
        return assetViews.stream()
                .map(asset -> evaluate(asset, productLine, Money.ofCents(query.originalAmountCents()), now))
                .sorted(Comparator
                        .comparing(CheckoutBenefitView::eligible).reversed()
                        .thenComparing(CheckoutBenefitView::estimatedDiscountCents, Comparator.reverseOrder())
                        .thenComparing(CheckoutBenefitView::validUntil)
                        .thenComparing(CheckoutBenefitView::benefitId))
                .toList();
    }

    private CheckoutBenefitView evaluate(AssetView asset, String productLine, Money amount, Instant now) {
        PricingBenefit benefit = PricingAssembler.toPricingBenefit(asset);
        BenefitEvaluation evaluation = pricing.evaluate(benefit, productLine, amount, now);
        return new CheckoutBenefitView(
                asset.assetId(),
                asset.type(),
                asset.title(),
                asset.rule(),
                asset.minimumSpendCents(),
                asset.productLine(),
                asset.validFrom(),
                asset.validUntil(),
                asset.status(),
                evaluation.eligible(),
                evaluation.reasonCode() == null ? null : evaluation.reasonCode().name(),
                evaluation.discountAmount().cents());
    }
}
