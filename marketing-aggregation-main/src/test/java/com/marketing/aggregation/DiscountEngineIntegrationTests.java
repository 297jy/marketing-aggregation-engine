package com.marketing.aggregation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.marketing.aggregation.asset.client.AssetFacade;
import com.marketing.aggregation.asset.client.AssetView;
import com.marketing.aggregation.asset.client.IssueAssetCommand;
import com.marketing.aggregation.ledger.client.DiscountLedgerFacade;
import com.marketing.aggregation.ledger.client.LedgerView;
import com.marketing.aggregation.ledger.client.PayLedgerCommand;
import com.marketing.aggregation.ledger.client.RechargeCommand;
import com.marketing.aggregation.ledger.client.RefundLedgerCommand;
import com.marketing.aggregation.ledger.client.RevokeLedgerCommand;
import com.marketing.aggregation.pricing.client.CalculateQuoteCommand;
import com.marketing.aggregation.pricing.client.CheckoutBenefitView;
import com.marketing.aggregation.pricing.client.CheckoutBenefitsQuery;
import com.marketing.aggregation.pricing.client.QuoteFacade;
import com.marketing.aggregation.pricing.client.QuoteView;
import com.marketing.aggregation.shared.domain.AssetStatus;
import com.marketing.aggregation.shared.domain.BenefitType;
import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.DiscountRule;
import com.marketing.aggregation.shared.domain.ErrorCode;
import com.marketing.aggregation.shared.domain.LedgerStatus;
import com.marketing.aggregation.shared.domain.UserId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@Import(DiscountEngineIntegrationTests.ClockConfig.class)
class DiscountEngineIntegrationTests {

    private static final Instant START = Instant.parse("2026-12-01T00:00:00Z");

    @Autowired
    private AssetFacade assets;

    @Autowired
    private QuoteFacade quotes;

    @Autowired
    private DiscountLedgerFacade ledgers;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetClock() {
        clock.set(START);
    }

    @Test
    void listsCouponsAndCheckoutBenefitsAndCalculatesBestOrRequestedBenefit() {
        String user = unique("user");
        IssueAssetCommand coupon = coupon(user, DiscountRule.fixed(2_000), 10_000, "ride",
                START.minus(1, ChronoUnit.HOURS), START.plus(1, ChronoUnit.DAYS));
        IssueAssetCommand card = card(user, DiscountRule.percentageOff(1_000, null), 0, "ride",
                START.minus(1, ChronoUnit.HOURS), START.plus(1, ChronoUnit.DAYS));
        AssetView issuedCoupon = assets.issueAsset(coupon);
        AssetView issuedCard = assets.issueAsset(card);

        assertEquals(List.of(issuedCoupon.assetId()),
                assets.listAssets(user, BenefitType.COUPON, null).stream().map(AssetView::assetId).toList());
        assertEquals(issuedCard.assetId(), assets.listAssets(user, BenefitType.CARD, AssetStatus.AVAILABLE)
                .getFirst().assetId());
        assertEquals(issuedCoupon.assetId(), assets.getAsset(user, issuedCoupon.assetId()).assetId());

        List<CheckoutBenefitView> checkout = quotes.listCheckoutBenefits(
                new CheckoutBenefitsQuery(user, "ride", 8_000));
        assertEquals(2, checkout.size());
        assertEquals(issuedCard.assetId(), checkout.getFirst().benefitId());
        assertTrue(checkout.getFirst().eligible());
        assertEquals(800, checkout.getFirst().estimatedDiscountCents());
        CheckoutBenefitView couponView = findBenefit(checkout, issuedCoupon.assetId());
        assertFalse(couponView.eligible());
        assertEquals(ErrorCode.ASSET_BELOW_MINIMUM_SPEND.name(), couponView.reasonCode());

        QuoteView best = quotes.calculateQuote(new CalculateQuoteCommand(user, "ride", 15_000, null));
        assertEquals(2_000, best.discountAmountCents());
        assertEquals(13_000, best.payableAmountCents());
        assertEquals(issuedCoupon.assetId(), best.appliedDiscounts().getFirst().benefitId());
        assertTrue(best.expiresAt().isAfter(best.calculatedAt()));

        QuoteView requestedCard = quotes.calculateQuote(
                new CalculateQuoteCommand(user, "ride", 15_000, issuedCard.assetId()));
        assertEquals(1_500, requestedCard.discountAmountCents());
        assertEquals(13_500, requestedCard.payableAmountCents());
        assertEquals(issuedCard.assetId(), requestedCard.appliedDiscounts().getFirst().benefitId());

        BusinessException ineligible = assertThrows(BusinessException.class, () -> quotes.calculateQuote(
                new CalculateQuoteCommand(user, "ride", 5_000, issuedCoupon.assetId())));
        assertEquals(ErrorCode.ASSET_BELOW_MINIMUM_SPEND, ineligible.code());

        BusinessException hidden = assertThrows(BusinessException.class, () -> quotes.calculateQuote(
                new CalculateQuoteCommand(unique("other-user"), "ride", 15_000, issuedCoupon.assetId())));
        assertEquals(ErrorCode.ASSET_NOT_FOUND, hidden.code());
    }

    @Test
    void rechargeFreezesPriceAndPaymentSurvivesCouponExpiryThenRefundExpiresAsset() {
        String user = unique("user");
        String orderId = unique("order");
        String rechargeKey = unique("recharge-key");
        String payKey = unique("pay-key");
        String refundKey = unique("refund-key");
        AssetView coupon = assets.issueAsset(coupon(user, DiscountRule.fixed(2_000), 10_000, "ride",
                START.minus(1, ChronoUnit.HOURS), START.plus(10, ChronoUnit.MINUTES)));
        QuoteView quote = quotes.calculateQuote(new CalculateQuoteCommand(user, "ride", 15_000, coupon.assetId()));
        assertEquals(13_000, quote.payableAmountCents());

        clock.advance(Duration.ofMinutes(5));
        LedgerView recharged = ledgers.recharge(new RechargeCommand(quote.quoteId(), orderId, rechargeKey));
        assertEquals(LedgerStatus.RECHARGED, recharged.status());
        assertEquals(15_000, recharged.originalAmountCents());
        assertEquals(2_000, recharged.discountAmountCents());
        assertEquals(13_000, recharged.payableAmountCents());
        assertEquals(1, recharged.entries().size());
        assertEquals(AssetStatus.LOCKED, assets.getAsset(user, coupon.assetId()).status());

        // 超过券有效期和报价有效期：支付使用充值时的快照，不能重新询价或失败。
        clock.advance(Duration.ofMinutes(20));
        LedgerView paid = ledgers.pay(new PayLedgerCommand(orderId, payKey));
        assertEquals(LedgerStatus.PAID, paid.status());
        assertEquals(13_000, paid.payableAmountCents());
        assertEquals(2, paid.entries().size());
        assertEquals(AssetStatus.USED, assets.getAsset(user, coupon.assetId()).status());

        LedgerView paidReplay = ledgers.pay(new PayLedgerCommand(orderId, payKey));
        assertEquals(paid.ledgerId(), paidReplay.ledgerId());
        assertEquals(2, paidReplay.entries().size());

        LedgerView refunded = ledgers.refund(new RefundLedgerCommand(orderId, refundKey, "rider cancelled"));
        assertEquals(LedgerStatus.REFUNDED, refunded.status());
        assertEquals(3, refunded.entries().size());
        assertEquals(AssetStatus.EXPIRED, assets.getAsset(user, coupon.assetId()).status());
        assertEquals(3, ledgers.refund(new RefundLedgerCommand(orderId, refundKey, "retry")).entries().size());
    }

    @Test
    void revokeReleasesBenefitAndAllowsItToBeUsedByANewOrder() {
        String user = unique("user");
        String firstOrder = unique("order");
        String secondOrder = unique("order");
        AssetView coupon = assets.issueAsset(coupon(user, DiscountRule.fixed(1_000), 0, "ride",
                START.minus(1, ChronoUnit.HOURS), START.plus(1, ChronoUnit.DAYS)));

        QuoteView firstQuote = quotes.calculateQuote(
                new CalculateQuoteCommand(user, "ride", 6_000, coupon.assetId()));
        String rechargeKey = unique("recharge-key");
        ledgers.recharge(new RechargeCommand(firstQuote.quoteId(), firstOrder, rechargeKey));
        assertEquals(AssetStatus.LOCKED, assets.getAsset(user, coupon.assetId()).status());

        String revokeKey = unique("revoke-key");
        LedgerView revoked = ledgers.revoke(new RevokeLedgerCommand(firstOrder, revokeKey, "order cancelled"));
        assertEquals(LedgerStatus.REVOKED, revoked.status());
        assertEquals(2, revoked.entries().size());
        assertEquals(AssetStatus.AVAILABLE, assets.getAsset(user, coupon.assetId()).status());
        assertEquals(2, ledgers.revoke(new RevokeLedgerCommand(firstOrder, revokeKey, "retry")).entries().size());

        BusinessException invalidPay = assertThrows(BusinessException.class,
                () -> ledgers.pay(new PayLedgerCommand(firstOrder, unique("pay-key"))));
        assertEquals(ErrorCode.LEDGER_STATE_CONFLICT, invalidPay.code());

        QuoteView secondQuote = quotes.calculateQuote(
                new CalculateQuoteCommand(user, "ride", 6_000, coupon.assetId()));
        ledgers.recharge(new RechargeCommand(secondQuote.quoteId(), secondOrder, unique("recharge-key")));
        assertEquals(AssetStatus.LOCKED, assets.getAsset(user, coupon.assetId()).status());
        ledgers.pay(new PayLedgerCommand(secondOrder, unique("pay-key")));
        LedgerView refunded = ledgers.refund(
                new RefundLedgerCommand(secondOrder, unique("refund-key"), "refund while coupon still valid"));
        assertEquals(LedgerStatus.REFUNDED, refunded.status());
        assertEquals(AssetStatus.AVAILABLE, assets.getAsset(user, coupon.assetId()).status());
    }

    @Test
    void expiredQuoteOrExpiredBenefitFailsRechargeWithoutCreatingLedger() {
        String user = unique("user");
        AssetView shortLived = assets.issueAsset(coupon(user, DiscountRule.fixed(500), 0, "ride",
                START.minus(1, ChronoUnit.HOURS), START.plus(10, ChronoUnit.MINUTES)));
        QuoteView quote = quotes.calculateQuote(
                new CalculateQuoteCommand(user, "ride", 3_000, shortLived.assetId()));

        // 11 分钟后报价仍有效，但券已过期；充值必须失败，不能悄悄换成新价格。
        clock.advance(Duration.ofMinutes(11));
        String order = unique("order");
        BusinessException expiredAsset = assertThrows(BusinessException.class, () -> ledgers.recharge(
                new RechargeCommand(quote.quoteId(), order, unique("recharge-key"))));
        assertEquals(ErrorCode.ASSET_EXPIRED, expiredAsset.code());
        assertLedgerMissing(order);
        assertEquals(ErrorCode.ASSET_EXPIRED.name(), findBenefit(quotes.listCheckoutBenefits(
                new CheckoutBenefitsQuery(user, "ride", 3_000)), shortLived.assetId()).reasonCode());

        String user2 = unique("user");
        AssetView coupon = assets.issueAsset(coupon(user2, DiscountRule.fixed(500), 0, "ride",
                START.minus(1, ChronoUnit.HOURS), START.plus(2, ChronoUnit.HOURS)));
        QuoteView quote2 = quotes.calculateQuote(
                new CalculateQuoteCommand(user2, "ride", 3_000, coupon.assetId()));
        clock.advance(Duration.ofMinutes(16));
        String order2 = unique("order");
        BusinessException expiredQuote = assertThrows(BusinessException.class, () -> ledgers.recharge(
                new RechargeCommand(quote2.quoteId(), order2, unique("recharge-key"))));
        assertEquals(ErrorCode.QUOTE_EXPIRED, expiredQuote.code());
        assertLedgerMissing(order2);
        assertEquals(AssetStatus.AVAILABLE, assets.getAsset(user2, coupon.assetId()).status());
    }

    @Test
    void rechargeIsIdempotentPerOrderAndRejectsConflictingReuse() {
        String user = unique("user");
        String order = unique("order");
        AssetView coupon = assets.issueAsset(coupon(user, DiscountRule.fixed(800), 0, "ride",
                START.minus(1, ChronoUnit.HOURS), START.plus(1, ChronoUnit.DAYS)));
        QuoteView quote = quotes.calculateQuote(
                new CalculateQuoteCommand(user, "ride", 4_000, coupon.assetId()));
        String key = unique("recharge-key");

        LedgerView first = ledgers.recharge(new RechargeCommand(quote.quoteId(), order, key));
        LedgerView replay = ledgers.recharge(new RechargeCommand(quote.quoteId(), order, key));
        assertEquals(first.ledgerId(), replay.ledgerId());
        assertEquals(1, replay.entries().size());

        BusinessException differentKey = assertThrows(BusinessException.class,
                () -> ledgers.recharge(new RechargeCommand(quote.quoteId(), order, unique("other-key"))));
        assertEquals(ErrorCode.ORDER_ALREADY_RECHARGED, differentKey.code());

        BusinessException otherOrder = assertThrows(BusinessException.class,
                () -> ledgers.recharge(new RechargeCommand(quote.quoteId(), unique("order"), unique("other-key"))));
        assertEquals(ErrorCode.QUOTE_ALREADY_RECHARGED, otherOrder.code());

        BusinessException keyReused = assertThrows(BusinessException.class,
                () -> ledgers.revoke(new RevokeLedgerCommand(order, key, "cancel")));
        assertEquals(ErrorCode.IDEMPOTENCY_KEY_REUSED, keyReused.code());
        assertEquals(AssetStatus.LOCKED, assets.getAsset(user, coupon.assetId()).status());
    }

    private void assertLedgerMissing(String orderId) {
        BusinessException missing = assertThrows(BusinessException.class, () -> ledgers.getLedger(orderId));
        assertEquals(ErrorCode.LEDGER_NOT_FOUND, missing.code());
    }

    private static CheckoutBenefitView findBenefit(List<CheckoutBenefitView> views, String assetId) {
        return views.stream()
                .filter(view -> view.benefitId().equals(assetId))
                .findFirst()
                .orElseThrow();
    }

    private static IssueAssetCommand coupon(
            String user,
            DiscountRule rule,
            long minimumSpendCents,
            String productLine,
            Instant validFrom,
            Instant validUntil) {
        return new IssueAssetCommand(
                UserId.of(user), BenefitType.COUPON, "测试优惠券", rule, minimumSpendCents,
                productLine, validFrom, validUntil);
    }

    private static IssueAssetCommand card(
            String user,
            DiscountRule rule,
            long minimumSpendCents,
            String productLine,
            Instant validFrom,
            Instant validUntil) {
        return new IssueAssetCommand(
                UserId.of(user), BenefitType.CARD, "测试折扣卡", rule, minimumSpendCents,
                productLine, validFrom, validUntil);
    }

    private static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ClockConfig {

        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock(START);
        }
    }

    static final class MutableClock extends Clock {

        private volatile Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void set(Instant instant) {
            this.now = instant;
        }

        void advance(Duration duration) {
            this.now = this.now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
