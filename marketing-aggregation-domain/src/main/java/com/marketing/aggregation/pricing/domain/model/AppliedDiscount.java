package com.marketing.aggregation.pricing.domain.model;

import com.marketing.aggregation.shared.domain.AssetId;
import com.marketing.aggregation.shared.domain.BenefitType;
import com.marketing.aggregation.shared.domain.DiscountRule;
import com.marketing.aggregation.shared.domain.Money;
import java.util.Objects;

/**
 * 报价时固化的一条优惠明细，后续流水直接引用该快照，不在支付时重新算价。
 */
public record AppliedDiscount(
        AssetId assetId,
        BenefitType assetType,
        String title,
        DiscountRule rule,
        Money discountAmount) {

    public AppliedDiscount {
        Objects.requireNonNull(assetId, "assetId");
        Objects.requireNonNull(assetType, "assetType");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(rule, "rule");
        Objects.requireNonNull(discountAmount, "discountAmount");
        if (!discountAmount.isPositive()) {
            throw new IllegalArgumentException("applied discount must be positive");
        }
    }
}
