package com.marketingdiscount.pricing.client;

import com.marketingdiscount.shared.domain.BenefitType;
import com.marketingdiscount.shared.domain.DiscountKind;

public record QuoteLineView(
        String benefitId,
        BenefitType benefitType,
        String title,
        DiscountKind discountKind,
        long ruleValue,
        Long maxDiscountCents,
        long discountAmountCents) {
}
