package com.marketing.aggregation.pricing.domain.model;

import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.ErrorCode;
import com.marketing.aggregation.shared.domain.Ids;
import com.marketing.aggregation.shared.domain.Money;
import com.marketing.aggregation.shared.domain.QuoteId;
import com.marketing.aggregation.shared.domain.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * 不可变报价快照。报价只描述“此刻按哪些权益算出的价格”，不锁定资产；
 * 订单派发调用充值用例后，流水才成为价格承诺。
 */
public record DiscountQuote(
        QuoteId id,
        UserId userId,
        String productLine,
        Money originalAmount,
        List<AppliedDiscount> appliedDiscounts,
        Money discountAmount,
        Money payableAmount,
        Instant calculatedAt,
        Instant expiresAt) {

    public DiscountQuote {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(userId, "userId");
        productLine = Ids.requireText(productLine, "productLine", 64);
        Objects.requireNonNull(originalAmount, "originalAmount");
        appliedDiscounts = List.copyOf(appliedDiscounts);
        Objects.requireNonNull(discountAmount, "discountAmount");
        Objects.requireNonNull(payableAmount, "payableAmount");
        Objects.requireNonNull(calculatedAt, "calculatedAt");
        Objects.requireNonNull(expiresAt, "expiresAt");
        if (!originalAmount.isPositive()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "originalAmount must be positive");
        }
        if (!expiresAt.isAfter(calculatedAt)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "quote expiresAt must be after calculatedAt");
        }
        Money lineTotal = appliedDiscounts.stream()
                .map(AppliedDiscount::discountAmount)
                .reduce(Money.zero(), Money::plus);
        if (!lineTotal.equals(discountAmount)) {
            throw new IllegalArgumentException("discountAmount must equal sum of applied discounts");
        }
        if (!discountAmount.plus(payableAmount).equals(originalAmount)) {
            throw new IllegalArgumentException("originalAmount must equal discountAmount + payableAmount");
        }
    }

    public boolean isExpiredAt(Instant now) {
        return !now.isBefore(expiresAt);
    }
}
