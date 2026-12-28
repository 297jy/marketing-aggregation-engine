package com.marketing.aggregation.asset.app.query;

import com.marketing.aggregation.asset.app.AssetAssembler;
import com.marketing.aggregation.asset.client.AssetView;
import com.marketing.aggregation.asset.domain.model.DiscountAsset;
import com.marketing.aggregation.asset.domain.repository.DiscountAssetRepository;
import com.marketing.aggregation.shared.domain.AssetId;
import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.ErrorCode;
import com.marketing.aggregation.shared.domain.UserId;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GetAssetQryExe {

    private final DiscountAssetRepository assets;
    private final Clock clock;

    public GetAssetQryExe(DiscountAssetRepository assets, Clock clock) {
        this.assets = assets;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AssetView execute(String ownerId, String assetId) {
        UserId user = UserId.of(ownerId);
        DiscountAsset asset = assets.findById(AssetId.of(assetId))
                .filter(candidate -> candidate.getOwnerId().equals(user))
                .orElseThrow(() -> new BusinessException(ErrorCode.ASSET_NOT_FOUND, "asset not found: " + assetId));
        return AssetAssembler.toView(asset, clock.instant());
    }
}
