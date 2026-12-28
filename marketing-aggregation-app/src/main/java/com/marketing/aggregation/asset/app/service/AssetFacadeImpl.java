package com.marketing.aggregation.asset.app.service;

import com.marketing.aggregation.asset.app.command.ChangeAssetStateCmdExe;
import com.marketing.aggregation.asset.app.command.IssueAssetCmdExe;
import com.marketing.aggregation.asset.app.query.GetAssetQryExe;
import com.marketing.aggregation.asset.app.query.ListAssetsQryExe;
import com.marketing.aggregation.asset.client.AssetFacade;
import com.marketing.aggregation.asset.client.AssetView;
import com.marketing.aggregation.asset.client.IssueAssetCommand;
import com.marketing.aggregation.shared.domain.AssetStatus;
import com.marketing.aggregation.shared.domain.BenefitType;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class AssetFacadeImpl implements AssetFacade {

    private final IssueAssetCmdExe issueAsset;
    private final ChangeAssetStateCmdExe changeState;
    private final ListAssetsQryExe listAssets;
    private final GetAssetQryExe getAsset;

    public AssetFacadeImpl(
            IssueAssetCmdExe issueAsset,
            ChangeAssetStateCmdExe changeState,
            ListAssetsQryExe listAssets,
            GetAssetQryExe getAsset) {
        this.issueAsset = issueAsset;
        this.changeState = changeState;
        this.listAssets = listAssets;
        this.getAsset = getAsset;
    }

    @Override
    public AssetView issueAsset(IssueAssetCommand command) {
        return issueAsset.execute(command);
    }

    @Override
    public List<AssetView> listAssets(String ownerId, BenefitType type, AssetStatus status) {
        return listAssets.execute(ownerId, type, status);
    }

    @Override
    public AssetView getAsset(String ownerId, String assetId) {
        return getAsset.execute(ownerId, assetId);
    }

    @Override
    public AssetView lockAsset(String assetId, String ownerId, String reference) {
        return changeState.lock(assetId, ownerId, reference);
    }

    @Override
    public AssetView releaseAsset(String assetId, String ownerId, String reference) {
        return changeState.release(assetId, ownerId, reference);
    }

    @Override
    public AssetView consumeAsset(String assetId, String ownerId, String reference) {
        return changeState.consume(assetId, ownerId, reference);
    }

    @Override
    public AssetView restoreAsset(String assetId, String ownerId, String reference) {
        return changeState.restore(assetId, ownerId, reference);
    }
}
