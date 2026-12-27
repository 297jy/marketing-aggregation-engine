package com.marketingdiscount.pricing.app;

import com.marketingdiscount.asset.client.AssetView;
import com.marketingdiscount.pricing.client.QuoteLineView;
import com.marketingdiscount.pricing.client.QuoteView;
import com.marketingdiscount.pricing.domain.model.AppliedDiscount;
import com.marketingdiscount.pricing.domain.model.DiscountQuote;
import com.marketingdiscount.pricing.domain.model.PricingBenefit;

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
                com.marketingdiscount.shared.domain.AssetId.of(asset.assetId()),
                asset.type(),
                asset.title(),
                asset.rule(),
                com.marketingdiscount.shared.domain.Money.ofCents(asset.minimumSpendCents()),
                asset.productLine(),
                asset.validFrom(),
                asset.validUntil(),
                asset.status());
    }
}
