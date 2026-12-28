package com.marketing.aggregation.pricing.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.marketing.aggregation.pricing.domain.model.BenefitEvaluation;
import com.marketing.aggregation.pricing.domain.model.DiscountQuote;
import com.marketing.aggregation.pricing.domain.model.PricingBenefit;
import com.marketing.aggregation.shared.domain.AssetId;
import com.marketing.aggregation.shared.domain.AssetStatus;
import com.marketing.aggregation.shared.domain.BenefitType;
import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.DiscountRule;
import com.marketing.aggregation.shared.domain.ErrorCode;
import com.marketing.aggregation.shared.domain.Money;
import com.marketing.aggregation.shared.domain.UserId;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.Test;

class DiscountPricingServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");
    private static final UserId USER = UserId.of("user-pricing-test");
    private static final Duration TTL = Duration.ofMinutes(15);
    private final DiscountPricingService service = new DiscountPricingService();

    @Test
    void autoSelectsLargestDiscountAmongEligibleBenefits() {
        PricingBenefit fixed = benefit("b-fixed", DiscountRule.fixed(2_000), 5_000, "ride", AssetStatus.AVAILABLE,
                NOW.minus(1, ChronoUnit.HOURS), NOW.plus(1, ChronoUnit.DAYS));
        PricingBenefit percent = benefit("b-percent", DiscountRule.percentageOff(2_500, 2_500L), 5_000, "ride",
                AssetStatus.AVAILABLE, NOW.minus(1, ChronoUnit.HOURS), NOW.plus(1, ChronoUnit.DAYS));
        PricingBenefit belowMinimum = benefit("b-min", DiscountRule.fixed(9_000), 10_001, "ride",
                AssetStatus.AVAILABLE, NOW.minus(1, ChronoUnit.HOURS), NOW.plus(1, ChronoUnit.DAYS));

        DiscountQuote quote = service.calculate(USER, "ride", Money.ofCents(10_000), null,
                List.of(fixed, percent, belowMinimum), NOW, TTL);

        assertEquals(Money.ofCents(2_500), quote.discountAmount());
        assertEquals(Money.ofCents(7_500), quote.payableAmount());
        assertEquals(assetId("b-percent").value(), quote.appliedDiscounts().getFirst().assetId().value());
        assertEquals(NOW.plus(TTL), quote.expiresAt());
    }

    @Test
    void requestedBenefitIsUsedWhenEligibleAndRejectedWithReasonOtherwise() {
        PricingBenefit fixed = benefit("b-fixed", DiscountRule.fixed(2_000), 5_000, "ride", AssetStatus.AVAILABLE,
                NOW.minus(1, ChronoUnit.HOURS), NOW.plus(1, ChronoUnit.DAYS));

        String requestedId = assetId("b-fixed").value();
        DiscountQuote quote = service.calculate(USER, "ride", Money.ofCents(8_000), requestedId,
                List.of(fixed), NOW, TTL);
        assertEquals(Money.ofCents(2_000), quote.discountAmount());

        BusinessException error = assertThrows(BusinessException.class, () -> service.calculate(
                USER, "ride", Money.ofCents(3_000), requestedId, List.of(fixed), NOW, TTL));
        assertEquals(ErrorCode.ASSET_BELOW_MINIMUM_SPEND, error.code());
    }

    @Test
    void eligibilityEvaluatesEveryRelevantReason() {
        assertReason(ErrorCode.ASSET_EXPIRED,
                benefit("expired", DiscountRule.fixed(100), 0, "ride", AssetStatus.AVAILABLE,
                        NOW.minus(2, ChronoUnit.HOURS), NOW.minus(1, ChronoUnit.HOURS)));
        assertReason(ErrorCode.ASSET_NOT_AVAILABLE,
                benefit("used", DiscountRule.fixed(100), 0, "ride", AssetStatus.USED,
                        NOW.minus(1, ChronoUnit.HOURS), NOW.plus(1, ChronoUnit.HOURS)));
        assertReason(ErrorCode.ASSET_NOT_YET_VALID,
                benefit("future", DiscountRule.fixed(100), 0, "ride", AssetStatus.AVAILABLE,
                        NOW.plus(1, ChronoUnit.HOURS), NOW.plus(2, ChronoUnit.HOURS)));
        assertReason(ErrorCode.ASSET_PRODUCT_LINE_MISMATCH,
                benefit("wrong-line", DiscountRule.fixed(100), 0, "delivery", AssetStatus.AVAILABLE,
                        NOW.minus(1, ChronoUnit.HOURS), NOW.plus(1, ChronoUnit.HOURS)));
        assertReason(ErrorCode.ASSET_BELOW_MINIMUM_SPEND,
                benefit("min-spend", DiscountRule.fixed(100), 5_000, "ride", AssetStatus.AVAILABLE,
                        NOW.minus(1, ChronoUnit.HOURS), NOW.plus(1, ChronoUnit.HOURS)));
    }

    @Test
    void noEligibleBenefitProducesFullPriceQuote() {
        PricingBenefit used = benefit("used", DiscountRule.fixed(100), 0, "ride", AssetStatus.USED,
                NOW.minus(1, ChronoUnit.HOURS), NOW.plus(1, ChronoUnit.HOURS));

        DiscountQuote quote = service.calculate(USER, "ride", Money.ofCents(3_000), null, List.of(used), NOW, TTL);

        assertEquals(Money.zero(), quote.discountAmount());
        assertEquals(Money.ofCents(3_000), quote.payableAmount());
        assertTrue(quote.appliedDiscounts().isEmpty());
    }

    @Test
    void missingRequestedBenefitAndInvalidAmountAreRejected() {
        BusinessException missing = assertThrows(BusinessException.class, () -> service.calculate(
                USER, "ride", Money.ofCents(3_000), "not-exist", List.of(), NOW, TTL));
        assertEquals(ErrorCode.ASSET_NOT_FOUND, missing.code());

        BusinessException invalid = assertThrows(BusinessException.class, () -> service.calculate(
                USER, "ride", Money.zero(), null, List.of(), NOW, TTL));
        assertEquals(ErrorCode.VALIDATION_ERROR, invalid.code());
    }

    @Test
    void quoteHasDeterministicExpiryBoundary() {
        DiscountQuote quote = service.calculate(USER, "ride", Money.ofCents(3_000), null, List.of(), NOW, TTL);

        assertTrue(!quote.isExpiredAt(quote.expiresAt().minusNanos(1)));
        assertTrue(quote.isExpiredAt(quote.expiresAt()));
    }

    private void assertReason(ErrorCode expected, PricingBenefit benefit) {
        BenefitEvaluation evaluation = service.evaluate(benefit, "ride", Money.ofCents(3_000), NOW);
        assertEquals(false, evaluation.eligible());
        assertEquals(expected, evaluation.reasonCode());
        assertEquals(Money.zero(), evaluation.discountAmount());
    }

    private static PricingBenefit benefit(
            String id,
            DiscountRule rule,
            long minimumSpend,
            String productLine,
            AssetStatus status,
            Instant from,
            Instant until) {
        return new PricingBenefit(
                AssetId.of(java.util.UUID.nameUUIDFromBytes(id.getBytes()).toString()),
                BenefitType.COUPON,
                "优惠 " + id,
                rule,
                Money.ofCents(minimumSpend),
                productLine,
                from,
                until,
                status);
    }

    private static AssetId assetId(String seed) {
        return AssetId.of(java.util.UUID.nameUUIDFromBytes(seed.getBytes()).toString());
    }
}
