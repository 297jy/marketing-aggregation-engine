package com.marketingdiscount.pricing.domain.model;

import com.marketingdiscount.shared.domain.ErrorCode;
import com.marketingdiscount.shared.domain.Money;
import java.util.Objects;

public record BenefitEvaluation(boolean eligible, ErrorCode reasonCode, Money discountAmount) {

    public BenefitEvaluation {
        Objects.requireNonNull(discountAmount, "discountAmount");
        if (eligible && reasonCode != null) {
            throw new IllegalArgumentException("eligible evaluation must not have a reason code");
        }
        if (!eligible && reasonCode == null) {
            throw new IllegalArgumentException("ineligible evaluation must have a reason code");
        }
    }

    public static BenefitEvaluation eligible(Money discountAmount) {
        return new BenefitEvaluation(true, null, discountAmount);
    }

    public static BenefitEvaluation ineligible(ErrorCode reasonCode) {
        return new BenefitEvaluation(false, reasonCode, Money.zero());
    }
}
