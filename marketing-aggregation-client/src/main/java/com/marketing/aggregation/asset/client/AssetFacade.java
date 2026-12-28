package com.marketing.aggregation.asset.client;

import com.marketing.aggregation.shared.domain.AssetStatus;
import com.marketing.aggregation.shared.domain.BenefitType;
import java.util.List;

/**
 * 用户权益资产上下文对外的同步契约。除 issueAsset 外，状态变更方法主要供 pricing/ledger 上下文编排调用。
 * 真正的 HTTP 适配器和营销活动玩法只通过此接口操作资产，不能直接访问仓储。
 */
public interface AssetFacade {

    AssetView issueAsset(IssueAssetCommand command);

    /**
     * @param type   可空，按券/卡过滤
     * @param status 可空，按对外可见状态过滤（可用但已过期会显示为 EXPIRED）
     */
    List<AssetView> listAssets(String ownerId, BenefitType type, AssetStatus status);

    AssetView getAsset(String ownerId, String assetId);

    AssetView lockAsset(String assetId, String ownerId, String reference);

    AssetView releaseAsset(String assetId, String ownerId, String reference);

    AssetView consumeAsset(String assetId, String ownerId, String reference);

    AssetView restoreAsset(String assetId, String ownerId, String reference);
}
