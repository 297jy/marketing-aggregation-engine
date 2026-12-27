package com.marketingdiscount.asset.domain.repository;

import com.marketingdiscount.asset.domain.model.DiscountAsset;
import com.marketingdiscount.shared.domain.AssetId;
import com.marketingdiscount.shared.domain.BenefitType;
import com.marketingdiscount.shared.domain.UserId;
import java.util.List;
import java.util.Optional;

public interface DiscountAssetRepository {

    Optional<DiscountAsset> findById(AssetId assetId);

    /**
     * 必须返回行锁保护后的最新状态；调用方负责在事务内使用。
     */
    Optional<DiscountAsset> findByIdForUpdate(AssetId assetId);

    List<DiscountAsset> findByOwner(UserId ownerId, BenefitType type);

    void insert(DiscountAsset asset);

    void update(DiscountAsset asset);
}
