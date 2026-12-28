package com.marketing.aggregation.asset.app.command;

import com.marketing.aggregation.asset.app.AssetAssembler;
import com.marketing.aggregation.asset.client.AssetView;
import com.marketing.aggregation.asset.domain.model.DiscountAsset;
import com.marketing.aggregation.asset.domain.repository.DiscountAssetRepository;
import com.marketing.aggregation.shared.domain.AssetId;
import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.ErrorCode;
import com.marketing.aggregation.shared.domain.UserId;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 资产锁定/释放/核销/返还用例，均通过报价 ID 作为引用做到领域级幂等与越权保护。
 */
@Service
public class ChangeAssetStateCmdExe {

    private final DiscountAssetRepository assets;
    private final Clock clock;

    public ChangeAssetStateCmdExe(DiscountAssetRepository assets, Clock clock) {
        this.assets = assets;
        this.clock = clock;
    }

    @Transactional
    public AssetView lock(String assetId, String ownerId, String reference) {
        Instant now = clock.instant();
        DiscountAsset asset = loadForUpdate(assetId, ownerId);
        asset.lock(reference, now);
        assets.update(asset);
        return AssetAssembler.toView(asset, now);
    }

    @Transactional
    public AssetView release(String assetId, String ownerId, String reference) {
        Instant now = clock.instant();
        DiscountAsset asset = loadForUpdate(assetId, ownerId);
        asset.release(reference, now);
        assets.update(asset);
        return AssetAssembler.toView(asset, now);
    }

    @Transactional
    public AssetView consume(String assetId, String ownerId, String reference) {
        Instant now = clock.instant();
        DiscountAsset asset = loadForUpdate(assetId, ownerId);
        asset.consume(reference, now);
        assets.update(asset);
        return AssetAssembler.toView(asset, now);
    }

    @Transactional
    public AssetView restore(String assetId, String ownerId, String reference) {
        Instant now = clock.instant();
        DiscountAsset asset = loadForUpdate(assetId, ownerId);
        asset.restoreAfterRefund(reference, now);
        assets.update(asset);
        return AssetAssembler.toView(asset, now);
    }

    private DiscountAsset loadForUpdate(String assetId, String ownerId) {
        DiscountAsset asset = assets.findByIdForUpdate(AssetId.of(assetId))
                .orElseThrow(() -> new BusinessException(ErrorCode.ASSET_NOT_FOUND, "asset not found: " + assetId));
        if (!asset.getOwnerId().equals(UserId.of(ownerId))) {
            // 不向调用方泄露他人的资产是否存在
            throw new BusinessException(ErrorCode.ASSET_NOT_FOUND, "asset not found: " + assetId);
        }
        return asset;
    }
}
