package com.marketing.aggregation.shared.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * 优惠规则：固定金额或按比例减免，可设置比例优惠的封顶金额。
 *
 * <p>FIXED_AMOUNT：value 为减免金额（分）。
 * PERCENTAGE：value 为减免比例（基点），1500 表示减免原价的 15%，不是 8.5 折。
 * maxDiscountCents 仅对 PERCENTAGE 生效，可为空。</p>
 */
public record DiscountRule(DiscountKind kind, long value, Long maxDiscountCents) {

    public DiscountRule {
        Objects.requireNonNull(kind, "kind");
        if (value <= 0) {
            throw new IllegalArgumentException("discount rule value must be positive");
        }
        if (maxDiscountCents != null && maxDiscountCents <= 0) {
            throw new IllegalArgumentException("maxDiscountCents must be positive when present");
        }
        if (kind == DiscountKind.FIXED_AMOUNT && maxDiscountCents != null) {
            throw new IllegalArgumentException("maxDiscountCents only applies to percentage discounts");
        }
        if (kind == DiscountKind.PERCENTAGE && value > 10_000) {
            throw new IllegalArgumentException("percentage discount value must be between 1 and 10000 bps");
        }
    }

    public static DiscountRule fixed(long amountOffCents) {
        return new DiscountRule(DiscountKind.FIXED_AMOUNT, amountOffCents, null);
    }

    public static DiscountRule percentageOff(long bps, Long maxDiscountCents) {
        return new DiscountRule(DiscountKind.PERCENTAGE, bps, maxDiscountCents);
    }

    /**
     * 按订单原始金额计算优惠额，结果永不为负，也不会超过原价。
     */
    public Money discountFor(Money originalAmount) {
        Objects.requireNonNull(originalAmount, "originalAmount");
        if (originalAmount.isZero()) {
            return Money.zero();
        }
        long discountCents;
        if (kind == DiscountKind.FIXED_AMOUNT) {
            discountCents = value;
        } else {
            BigDecimal raw = BigDecimal.valueOf(originalAmount.cents())
                    .multiply(BigDecimal.valueOf(value))
                    .divide(BigDecimal.valueOf(10_000), 0, RoundingMode.HALF_UP);
            discountCents = raw.longValueExact();
            if (maxDiscountCents != null) {
                discountCents = Math.min(discountCents, maxDiscountCents);
            }
        }
        return Money.ofCents(Math.min(discountCents, originalAmount.cents()));
    }
}
