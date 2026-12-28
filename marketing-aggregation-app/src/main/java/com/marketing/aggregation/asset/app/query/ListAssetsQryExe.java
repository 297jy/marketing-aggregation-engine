package com.marketing.aggregation.asset.app.query;

import com.marketing.aggregation.asset.app.AssetAssembler;
import com.marketing.aggregation.asset.client.AssetView;
import com.marketing.aggregation.asset.domain.repository.DiscountAssetRepository;
import com.marketing.aggregation.shared.domain.AssetStatus;
import com.marketing.aggregation.shared.domain.BenefitType;
import com.marketing.aggregation.shared.domain.UserId;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ListAssetsQryExe {

    private final DiscountAssetRepository assets;
    private final Clock clock;

    public ListAssetsQryExe(DiscountAssetRepository assets, Clock clock) {
        this.assets = assets;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<AssetView> execute(String ownerId, BenefitType type, AssetStatus status) {
        UserId user = UserId.of(ownerId);
        Instant now = clock.instant();
        return assets.findByOwner(user, type).stream()
                .map(asset -> AssetAssembler.toView(asset, now))
                .filter(view -> status == null || view.status() == status)
                .sorted(Comparator.comparing(AssetView::validUntil).thenComparing(AssetView::assetId))
                .toList();
    }
}
