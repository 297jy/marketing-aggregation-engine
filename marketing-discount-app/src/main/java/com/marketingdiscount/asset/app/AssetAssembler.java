package com.marketingdiscount.asset.app;

import com.marketingdiscount.asset.client.AssetView;
import com.marketingdiscount.asset.domain.model.DiscountAsset;
import java.time.Instant;

public final class AssetAssembler {

    private AssetAssembler() {
    }

    public static AssetView toView(DiscountAsset asset, Instant now) {
        return new AssetView(
                asset.getId().value(),
                asset.getOwnerId().value(),
                asset.getType(),
                asset.getTitle(),
                asset.getRule(),
                asset.getMinimumSpend().cents(),
                asset.getProductLine(),
                asset.getValidFrom(),
                asset.getValidUntil(),
                asset.effectiveStatus(now),
                asset.getCreatedAt(),
                asset.getUpdatedAt());
    }
}
