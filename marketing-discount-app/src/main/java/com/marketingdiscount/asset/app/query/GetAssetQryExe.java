package com.marketingdiscount.asset.app.query;

import com.marketingdiscount.asset.app.AssetAssembler;
import com.marketingdiscount.asset.client.AssetView;
import com.marketingdiscount.asset.domain.model.DiscountAsset;
import com.marketingdiscount.asset.domain.repository.DiscountAssetRepository;
import com.marketingdiscount.shared.domain.AssetId;
import com.marketingdiscount.shared.domain.BusinessException;
import com.marketingdiscount.shared.domain.ErrorCode;
import com.marketingdiscount.shared.domain.UserId;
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
