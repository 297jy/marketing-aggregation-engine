package com.marketingdiscount.asset.app.command;

import com.marketingdiscount.asset.app.AssetAssembler;
import com.marketingdiscount.asset.client.AssetView;
import com.marketingdiscount.asset.client.IssueAssetCommand;
import com.marketingdiscount.asset.domain.model.DiscountAsset;
import com.marketingdiscount.asset.domain.repository.DiscountAssetRepository;
import com.marketingdiscount.shared.domain.AssetId;
import com.marketingdiscount.shared.domain.BusinessException;
import com.marketingdiscount.shared.domain.ErrorCode;
import com.marketingdiscount.shared.domain.Money;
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
