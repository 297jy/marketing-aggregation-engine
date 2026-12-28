package com.marketing.aggregation.asset.domain.model;

import com.marketing.aggregation.shared.domain.AssetId;
import com.marketing.aggregation.shared.domain.AssetStatus;
import com.marketing.aggregation.shared.domain.BenefitType;
import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.DiscountRule;
import com.marketing.aggregation.shared.domain.ErrorCode;
import com.marketing.aggregation.shared.domain.Ids;
import com.marketing.aggregation.shared.domain.Money;
import com.marketing.aggregation.shared.domain.UserId;
import java.time.Instant;
import java.util.Objects;

/**
 * 用户权益资产聚合根，当前承载优惠券与折扣卡。
 *
 * <p>状态机：AVAILABLE --lock--> LOCKED --consume--> USED --refund--> AVAILABLE/EXPIRED；
 * LOCKED --release--> AVAILABLE。所有状态变化都以报价 ID 作为锁定/核销引用，防止误操作他人的占用。</p>
 */
public final class DiscountAsset {

    private final AssetId id;
    private final UserId ownerId;
    private final BenefitType type;
    private final String title;
    private final DiscountRule rule;
    private final Money minimumSpend;
    private final String productLine;
    private final Instant validFrom;
    private final Instant validUntil;
    private final Instant createdAt;

    private AssetStatus status;
    private String lockReference;
    private String usedReference;
    private Instant updatedAt;

    private DiscountAsset(
            AssetId id,
            UserId ownerId,
            BenefitType type,
            String title,
            DiscountRule rule,
            Money minimumSpend,
            String productLine,
            Instant validFrom,
            Instant validUntil,
            AssetStatus status,
            String lockReference,
            String usedReference,
            Instant createdAt,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.ownerId = Objects.requireNonNull(ownerId, "ownerId");
        this.type = Objects.requireNonNull(type, "type");
        this.title = title;
        this.rule = Objects.requireNonNull(rule, "rule");
        this.minimumSpend = Objects.requireNonNull(minimumSpend, "minimumSpend");
        this.productLine = productLine;
        this.validFrom = Objects.requireNonNull(validFrom, "validFrom");
        this.validUntil = Objects.requireNonNull(validUntil, "validUntil");
        this.status = Objects.requireNonNull(status, "status");
        this.lockReference = lockReference;
        this.usedReference = usedReference;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public static DiscountAsset issue(
            AssetId id,
            UserId ownerId,
            BenefitType type,
            String title,
            DiscountRule rule,
            Money minimumSpend,
            String productLine,
            Instant validFrom,
            Instant validUntil,
            Instant now) {
        String normalizedTitle = Ids.requireText(title, "title", 128);
        String normalizedProductLine = Ids.requireText(productLine, "productLine", 64);
        Objects.requireNonNull(validFrom, "validFrom");
        Objects.requireNonNull(validUntil, "validUntil");
        Objects.requireNonNull(now, "now");
        if (!validUntil.isAfter(validFrom)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "validUntil must be after validFrom");
        }
        return new DiscountAsset(
                id, ownerId, type, normalizedTitle, rule, minimumSpend, normalizedProductLine,
                validFrom, validUntil, AssetStatus.AVAILABLE, null, null, now, now);
    }

    /**
     * 仅供仓储适配器重建聚合，不执行状态校验。
     */
    public static DiscountAsset rehydrate(
            AssetId id,
            UserId ownerId,
            BenefitType type,
            String title,
            DiscountRule rule,
            Money minimumSpend,
            String productLine,
            Instant validFrom,
            Instant validUntil,
            AssetStatus status,
            String lockReference,
            String usedReference,
            Instant createdAt,
            Instant updatedAt) {
        return new DiscountAsset(
                id, ownerId, type, title, rule, minimumSpend, productLine, validFrom, validUntil,
                status, lockReference, usedReference, createdAt, updatedAt);
    }

    /**
     * 对外展示时把“已过期但尚未被任务改为 EXPIRED”的可用资产显示为 EXPIRED，查询不产生写副作用。
     */
    public AssetStatus effectiveStatus(Instant now) {
        if (status == AssetStatus.AVAILABLE && !now.isBefore(validUntil)) {
            return AssetStatus.EXPIRED;
        }
        return status;
    }

    public boolean isUsableAt(Instant now) {
        return status == AssetStatus.AVAILABLE
                && !now.isBefore(validFrom)
                && now.isBefore(validUntil);
    }

    /**
     * 锁定资产。同一报价重复锁定为幂等操作；锁定一旦生效，支付核销不再受 coupon 自身过期时间影响。
     */
    public void lock(String reference, Instant now) {
        String ref = Ids.requireText(reference, "lock reference", 64);
        Objects.requireNonNull(now, "now");
        if (status == AssetStatus.LOCKED && ref.equals(lockReference)) {
            return;
        }
        if (!now.isBefore(validUntil)) {
            throw new BusinessException(ErrorCode.ASSET_EXPIRED, "asset has expired: " + id.value());
        }
        if (now.isBefore(validFrom)) {
            throw new BusinessException(ErrorCode.ASSET_NOT_YET_VALID, "asset is not yet valid: " + id.value());
        }
        if (status != AssetStatus.AVAILABLE) {
            throw new BusinessException(ErrorCode.ASSET_NOT_AVAILABLE,
                    "asset is not available in status " + status + ": " + id.value());
        }
        this.status = AssetStatus.LOCKED;
        this.lockReference = ref;
        this.updatedAt = now;
    }

    /**
     * 订单撤销/超时：释放本报价持有的锁定。
     */
    public void release(String reference, Instant now) {
        Objects.requireNonNull(now, "now");
        requireHeldBy(reference, AssetStatus.LOCKED, "release");
        this.status = AssetStatus.AVAILABLE;
        this.lockReference = null;
        this.updatedAt = now;
    }

    /**
     * 订单支付：把锁定权益核销。已由同一报价核销时重放无副作用。
     */
    public void consume(String reference, Instant now) {
        Objects.requireNonNull(now, "now");
        String ref = Ids.requireText(reference, "consume reference", 64);
        if (status == AssetStatus.USED && ref.equals(usedReference)) {
            return;
        }
        requireHeldBy(reference, AssetStatus.LOCKED, "consume");
        this.status = AssetStatus.USED;
        this.usedReference = ref;
        this.lockReference = null;
        this.updatedAt = now;
    }

    /**
     * 全额退款：返还已核销权益；若已过有效期则进入 EXPIRED，不再可用。
     */
    public void restoreAfterRefund(String reference, Instant now) {
        Objects.requireNonNull(now, "now");
        requireHeldBy(reference, AssetStatus.USED, "restore");
        this.status = now.isBefore(validUntil) ? AssetStatus.AVAILABLE : AssetStatus.EXPIRED;
        this.usedReference = null;
        this.updatedAt = now;
    }

    private void requireHeldBy(String reference, AssetStatus expectedStatus, String action) {
        String ref = Ids.requireText(reference, "reference", 64);
        String heldReference = expectedStatus == AssetStatus.USED ? usedReference : lockReference;
        if (status != expectedStatus || !ref.equals(heldReference)) {
            throw new BusinessException(ErrorCode.ASSET_NOT_AVAILABLE,
                    "asset cannot be " + action + "d in status " + status + ": " + id.value());
        }
    }

    public AssetId getId() {
        return id;
    }

    public UserId getOwnerId() {
        return ownerId;
    }

    public BenefitType getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public DiscountRule getRule() {
        return rule;
    }

    public Money getMinimumSpend() {
        return minimumSpend;
    }

    public String getProductLine() {
        return productLine;
    }

    public Instant getValidFrom() {
        return validFrom;
    }

    public Instant getValidUntil() {
        return validUntil;
    }

    public AssetStatus getStatus() {
        return status;
    }

    public String getLockReference() {
        return lockReference;
    }

    public String getUsedReference() {
        return usedReference;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
