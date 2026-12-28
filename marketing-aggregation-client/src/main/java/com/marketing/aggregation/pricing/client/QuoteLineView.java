package com.marketing.aggregation.pricing.client;

import com.marketing.aggregation.shared.domain.BenefitType;
import com.marketing.aggregation.shared.domain.DiscountKind;

public record QuoteLineView(
        String benefitId,
        BenefitType benefitType,
        String title,
        DiscountKind discountKind,
        long ruleValue,
        Long maxDiscountCents,
        long discountAmountCents) {
}
