package com.marketingdiscount.pricing.client;

import com.marketingdiscount.shared.domain.AssetStatus;
import com.marketingdiscount.shared.domain.BenefitType;
import com.marketingdiscount.shared.domain.DiscountRule;
import java.time.Instant;

/**
 * 结算页券列表条目：同时返回是否可用、不可用原因与预计优惠，可直接用于前端置灰和排序。
 */
public record CheckoutBenefitView(
        String benefitId,
        BenefitType type,
        String title,
        DiscountRule rule,
        long minimumSpendCents,
        String productLine,
        Instant validFrom,
        Instant validUntil,
        AssetStatus status,
        boolean eligible,
        String reasonCode,
        long estimatedDiscountCents) {
}
