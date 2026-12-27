package com.marketingdiscount.asset.client;

import com.marketingdiscount.shared.domain.AssetStatus;
import com.marketingdiscount.shared.domain.BenefitType;
import com.marketingdiscount.shared.domain.DiscountRule;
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
