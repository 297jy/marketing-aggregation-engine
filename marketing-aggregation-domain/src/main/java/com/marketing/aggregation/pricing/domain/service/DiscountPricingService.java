package com.marketing.aggregation.pricing.domain.service;

import com.marketing.aggregation.pricing.domain.model.AppliedDiscount;
import com.marketing.aggregation.pricing.domain.model.BenefitEvaluation;
import com.marketing.aggregation.pricing.domain.model.DiscountQuote;
import com.marketing.aggregation.pricing.domain.model.PricingBenefit;
import com.marketing.aggregation.shared.domain.AssetStatus;
import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.DiscountRule;
import com.marketing.aggregation.shared.domain.ErrorCode;
import com.marketing.aggregation.shared.domain.Ids;
import com.marketing.aggregation.shared.domain.Money;
import com.marketing.aggregation.shared.domain.QuoteId;
import com.marketing.aggregation.shared.domain.UserId;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 无状态优惠定价领域服务。选择规则本版本刻意保持简单：
 * 用户指定权益时只校验并使用该权益；未指定时自动选择本次优惠金额最大的一个权益。
 * 单笔报价最多使用一个权益，不使用未明确的叠加规则。
 */
public final class DiscountPricingService {

    public BenefitEvaluation evaluate(
            PricingBenefit benefit,
            String productLine,
            Money originalAmount,
            Instant now) {
        Objects.requireNonNull(benefit, "benefit");
        Objects.requireNonNull(originalAmount, "originalAmount");
        Objects.requireNonNull(now, "now");
        if (benefit.status() == AssetStatus.EXPIRED) {
            return BenefitEvaluation.ineligible(ErrorCode.ASSET_EXPIRED);
        }
        if (benefit.status() != AssetStatus.AVAILABLE) {
            return BenefitEvaluation.ineligible(ErrorCode.ASSET_NOT_AVAILABLE);
        }
        if (now.isBefore(benefit.validFrom())) {
            return BenefitEvaluation.ineligible(ErrorCode.ASSET_NOT_YET_VALID);
        }
        if (!now.isBefore(benefit.validUntil())) {
            return BenefitEvaluation.ineligible(ErrorCode.ASSET_EXPIRED);
        }
        if (!benefit.productLine().equals(productLine)) {
            return BenefitEvaluation.ineligible(ErrorCode.ASSET_PRODUCT_LINE_MISMATCH);
        }
        if (originalAmount.isLessThan(benefit.minimumSpend())) {
            return BenefitEvaluation.ineligible(ErrorCode.ASSET_BELOW_MINIMUM_SPEND);
        }
        Money discount = benefit.rule().discountFor(originalAmount);
        if (!discount.isPositive()) {
            return BenefitEvaluation.ineligible(ErrorCode.ASSET_ZERO_DISCOUNT);
        }
        return BenefitEvaluation.eligible(discount);
    }

    public DiscountQuote calculate(
            UserId userId,
            String productLine,
            Money originalAmount,
            String requestedAssetId,
            List<PricingBenefit> benefits,
            Instant now,
            Duration quoteTtl) {
        Objects.requireNonNull(userId, "userId");
        String line = Ids.requireText(productLine, "productLine", 64);
        Objects.requireNonNull(originalAmount, "originalAmount");
        Objects.requireNonNull(benefits, "benefits");
        Objects.requireNonNull(now, "now");
        if (!originalAmount.isPositive()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "originalAmount must be positive");
        }
        if (quoteTtl == null || quoteTtl.isZero() || quoteTtl.isNegative()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "quote ttl must be positive");
        }

        Optional<PricingBenefit> chosen;
        if (requestedAssetId != null && !requestedAssetId.isBlank()) {
            String requested = requestedAssetId.trim();
            PricingBenefit benefit = benefits.stream()
                    .filter(candidate -> candidate.id().value().equals(requested))
                    .findFirst()
                    .orElseThrow(() -> new BusinessException(
                            ErrorCode.ASSET_NOT_FOUND, "benefit not found for user: " + requested));
            BenefitEvaluation evaluation = evaluate(benefit, line, originalAmount, now);
            if (!evaluation.eligible()) {
                throw new BusinessException(evaluation.reasonCode(),
                        "benefit is not eligible: " + requested + " (" + evaluation.reasonCode() + ")");
            }
            chosen = Optional.of(benefit);
        } else {
            chosen = selectBest(benefits, line, originalAmount, now);
        }

        List<AppliedDiscount> applied = new ArrayList<>();
        Money discountAmount = Money.zero();
        if (chosen.isPresent()) {
            PricingBenefit benefit = chosen.get();
            Money discount = benefit.rule().discountFor(originalAmount);
            AppliedDiscount lineItem = new AppliedDiscount(
                    benefit.id(),
                    benefit.type(),
                    benefit.title(),
                    benefit.rule(),
                    discount);
            applied.add(lineItem);
            discountAmount = discount;
        }
        Money payable = originalAmount.minus(discountAmount);
        return new DiscountQuote(
                QuoteId.newId(),
                userId,
                line,
                originalAmount,
                applied,
                discountAmount,
                payable,
                now,
                now.plus(quoteTtl));
    }

    private Optional<PricingBenefit> selectBest(
            List<PricingBenefit> benefits,
            String productLine,
            Money originalAmount,
            Instant now) {
        return benefits.stream()
                .filter(benefit -> evaluate(benefit, productLine, originalAmount, now).eligible())
                .max(Comparator
                        .comparing((PricingBenefit benefit) -> benefit.rule().discountFor(originalAmount))
                        .thenComparing(benefit -> benefit.validUntil(), Comparator.reverseOrder())
                        .thenComparing(benefit -> benefit.id().value(), Comparator.reverseOrder()));
    }
}
