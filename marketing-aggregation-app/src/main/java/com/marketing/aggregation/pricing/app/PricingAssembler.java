package com.marketing.aggregation.pricing.app;

import com.marketing.aggregation.asset.client.AssetView;
import com.marketing.aggregation.pricing.client.QuoteLineView;
import com.marketing.aggregation.pricing.client.QuoteView;
import com.marketing.aggregation.pricing.domain.model.AppliedDiscount;
import com.marketing.aggregation.pricing.domain.model.DiscountQuote;
import com.marketing.aggregation.pricing.domain.model.PricingBenefit;

public final class PricingAssembler {

    private PricingAssembler() {
    }

    public static QuoteLineView toLineView(AppliedDiscount discount) {
        return new QuoteLineView(
                discount.assetId().value(),
                discount.assetType(),
                discount.title(),
                discount.rule().kind(),
                discount.rule().value(),
                discount.rule().maxDiscountCents(),
                discount.discountAmount().cents());
    }

    public static QuoteView toView(DiscountQuote quote) {
        return new QuoteView(
                quote.id().value(),
                quote.userId().value(),
                quote.productLine(),
                quote.originalAmount().cents(),
                quote.discountAmount().cents(),
                quote.payableAmount().cents(),
                quote.appliedDiscounts().stream().map(PricingAssembler::toLineView).toList(),
                quote.calculatedAt(),
                quote.expiresAt());
    }

    public static PricingBenefit toPricingBenefit(AssetView asset) {
        return new PricingBenefit(
                com.marketing.aggregation.shared.domain.AssetId.of(asset.assetId()),
                asset.type(),
                asset.title(),
                asset.rule(),
                com.marketing.aggregation.shared.domain.Money.ofCents(asset.minimumSpendCents()),
                asset.productLine(),
                asset.validFrom(),
                asset.validUntil(),
                asset.status());
    }
}
