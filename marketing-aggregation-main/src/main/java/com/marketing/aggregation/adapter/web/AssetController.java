package com.marketing.aggregation.adapter.web;

import com.marketing.aggregation.asset.client.AssetFacade;
import com.marketing.aggregation.asset.client.AssetView;
import com.marketing.aggregation.asset.client.IssueAssetCommand;
import com.marketing.aggregation.adapter.web.Requests.IssueBenefitRequest;
import com.marketing.aggregation.shared.domain.AssetStatus;
import com.marketing.aggregation.shared.domain.BenefitType;
import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.ErrorCode;
import com.marketing.aggregation.shared.domain.UserId;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class AssetController {

    private final AssetFacade assets;

    public AssetController(AssetFacade assets) {
        this.assets = assets;
    }

    /**
     * 发券/发卡入口，营销活动玩法在上游调用此接口把权益落入用户资产。
     */
    @PostMapping("/benefits")
    @ResponseStatus(HttpStatus.CREATED)
    public AssetView issueBenefit(@Valid @RequestBody IssueBenefitRequest request) {
        return assets.issueAsset(new IssueAssetCommand(
                UserId.of(request.ownerId()),
                request.type(),
                request.title(),
                request.rule(),
                request.minimumSpendCents(),
                request.productLine(),
                request.validFrom(),
                request.validUntil()));
    }

    @GetMapping("/users/{userId}/benefits")
    public List<AssetView> listBenefits(
            @PathVariable String userId,
            @RequestParam(required = false) BenefitType type,
            @RequestParam(required = false) AssetStatus status) {
        return assets.listAssets(userId, type, status);
    }

    @GetMapping("/users/{userId}/coupons")
    public List<AssetView> listMyCoupons(
            @PathVariable String userId,
            @RequestParam(required = false) AssetStatus status) {
        return assets.listAssets(userId, BenefitType.COUPON, status);
    }

    @GetMapping("/users/{userId}/cards")
    public List<AssetView> listMyCards(
            @PathVariable String userId,
            @RequestParam(required = false) AssetStatus status) {
        return assets.listAssets(userId, BenefitType.CARD, status);
    }

    @GetMapping("/users/{userId}/benefits/{assetId}")
    public AssetView getBenefit(@PathVariable String userId, @PathVariable String assetId) {
        return assets.getAsset(userId, assetId);
    }

    @GetMapping("/users/{userId}/coupons/{assetId}")
    public AssetView getCoupon(@PathVariable String userId, @PathVariable String assetId) {
        AssetView asset = assets.getAsset(userId, assetId);
        if (asset.type() != BenefitType.COUPON) {
            throw new BusinessException(ErrorCode.ASSET_NOT_FOUND, "coupon not found: " + assetId);
        }
        return asset;
    }
}
