package com.marketing.aggregation.asset.app.command;

import com.marketing.aggregation.asset.app.AssetAssembler;
import com.marketing.aggregation.asset.client.AssetView;
import com.marketing.aggregation.asset.client.IssueAssetCommand;
import com.marketing.aggregation.asset.domain.model.DiscountAsset;
import com.marketing.aggregation.asset.domain.repository.DiscountAssetRepository;
import com.marketing.aggregation.shared.domain.AssetId;
import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.ErrorCode;
import com.marketing.aggregation.shared.domain.Money;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IssueAssetCmdExe {

    private final DiscountAssetRepository assets;
    private final Clock clock;

    public IssueAssetCmdExe(DiscountAssetRepository assets, Clock clock) {
        this.assets = assets;
        this.clock = clock;
    }

    @Transactional
    public AssetView execute(IssueAssetCommand command) {
        if (command.minimumSpendCents() < 0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "minimumSpendCents must not be negative");
        }
        Instant now = clock.instant();
        DiscountAsset asset = DiscountAsset.issue(
                AssetId.newId(),
                command.ownerId(),
                command.type(),
                command.title(),
                command.rule(),
                Money.ofCents(command.minimumSpendCents()),
                command.productLine(),
                command.validFrom(),
                command.validUntil(),
                now);
        assets.insert(asset);
        return AssetAssembler.toView(asset, now);
    }
}
