package com.marketing.aggregation.asset.client;

import com.marketing.aggregation.shared.domain.AssetStatus;
import com.marketing.aggregation.shared.domain.BenefitType;
import com.marketing.aggregation.shared.domain.DiscountRule;
import java.time.Instant;

public record AssetView(
        String assetId,
        String ownerId,
        BenefitType type,
        String title,
        DiscountRule rule,
        long minimumSpendCents,
        String productLine,
        Instant validFrom,
        Instant validUntil,
        AssetStatus status,
        Instant createdAt,
        Instant updatedAt) {
}
