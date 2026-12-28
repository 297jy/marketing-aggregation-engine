package com.marketing.aggregation.ledger.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.marketing.aggregation.pricing.domain.model.DiscountQuote;
import com.marketing.aggregation.pricing.domain.service.DiscountPricingService;
import com.marketing.aggregation.shared.domain.AssetId;
import com.marketing.aggregation.shared.domain.AssetStatus;
import com.marketing.aggregation.shared.domain.BenefitType;
import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.DiscountRule;
import com.marketing.aggregation.shared.domain.ErrorCode;
import com.marketing.aggregation.shared.domain.IdempotencyKey;
import com.marketing.aggregation.shared.domain.LedgerStatus;
import com.marketing.aggregation.shared.domain.Money;
import com.marketing.aggregation.shared.domain.OrderId;
import com.marketing.aggregation.shared.domain.UserId;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.Test;

class DiscountLedgerTest {

    private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");
    private static final UserId USER = UserId.of("user-ledger-test");
    private static final IdempotencyKey RECHARGE_KEY = IdempotencyKey.of("recharge-1");
    private static final IdempotencyKey PAY_KEY = IdempotencyKey.of("pay-1");
    private static final IdempotencyKey REFUND_KEY = IdempotencyKey.of("refund-1");
    private static final IdempotencyKey REVOKE_KEY = IdempotencyKey.of("revoke-1");

    @Test
    void rechargeFreezesAmountsAndLifecycleIsAppendOnlyAndIdempotent() {
        DiscountLedger ledger = recharge();

        assertEquals(LedgerStatus.RECHARGED, ledger.getStatus());
        assertEquals(Money.ofCents(8_000), ledger.getPayableAmount());
        assertEquals(1, ledger.getEntries().size());
        assertFalse(ledger.pay(PAY_KEY, NOW.plus(1, ChronoUnit.HOURS)) == false);
        assertTrue(ledger.pay(PAY_KEY, NOW.plus(2, ChronoUnit.HOURS)) == false);
        assertEquals(2, ledger.getEntries().size());

        assertTrue(ledger.refund(REFUND_KEY, "rider cancelled", NOW.plus(3, ChronoUnit.HOURS)));
        assertFalse(ledger.refund(REFUND_KEY, "different retry text", NOW.plus(4, ChronoUnit.HOURS)));

        assertEquals(LedgerStatus.REFUNDED, ledger.getStatus());
        assertEquals(List.of(LedgerStatus.RECHARGED, LedgerStatus.PAID, LedgerStatus.REFUNDED),
                ledger.getEntries().stream().map(LedgerEntry::type).toList());
        assertEquals(List.of(1, 2, 3), ledger.getEntries().stream().map(LedgerEntry::sequence).toList());
        assertEquals(NOW.plus(1, ChronoUnit.HOURS), ledger.getEntries().get(1).occurredAt());
    }

    @Test
    void revokeOnlyWorksBeforePaymentAndReleasesNothingOnReplay() {
        DiscountLedger ledger = recharge();

        assertTrue(ledger.revoke(REVOKE_KEY, "order cancelled", NOW.plusSeconds(5)));
        assertFalse(ledger.revoke(REVOKE_KEY, "repeat", NOW.plusSeconds(6)));
        assertEquals(LedgerStatus.REVOKED, ledger.getStatus());

        BusinessException error = assertThrows(BusinessException.class,
                () -> ledger.pay(PAY_KEY, NOW.plusSeconds(7)));
        assertEquals(ErrorCode.LEDGER_STATE_CONFLICT, error.code());
        assertEquals(2, ledger.getEntries().size());
    }

    @Test
    void idempotencyKeyCannotBeReusedForAnotherAction() {
        DiscountLedger ledger = recharge();

        BusinessException error = assertThrows(BusinessException.class,
                () -> ledger.pay(RECHARGE_KEY, NOW.plusSeconds(10)));

        assertEquals(ErrorCode.IDEMPOTENCY_KEY_REUSED, error.code());
        assertEquals(LedgerStatus.RECHARGED, ledger.getStatus());
    }

    @Test
    void expiredQuoteCannotBeRecharged() {
        DiscountQuote quote = quote(NOW);
        BusinessException error = assertThrows(BusinessException.class,
                () -> DiscountLedger.recharge(quote, OrderId.of("order-1"), RECHARGE_KEY,
                        NOW.plus(15, ChronoUnit.MINUTES)));

        assertEquals(ErrorCode.QUOTE_EXPIRED, error.code());
    }

    @Test
    void paymentAfterASecondDifferentCommandKeyIsRejected() {
        DiscountLedger ledger = recharge();
        ledger.pay(PAY_KEY, NOW.plusSeconds(1));

        BusinessException error = assertThrows(BusinessException.class,
                () -> ledger.pay(IdempotencyKey.of("pay-2"), NOW.plusSeconds(2)));
        assertEquals(ErrorCode.LEDGER_STATE_CONFLICT, error.code());
    }

    private DiscountLedger recharge() {
        return DiscountLedger.recharge(quote(NOW), OrderId.of("order-1"), RECHARGE_KEY, NOW);
    }

    private DiscountQuote quote(Instant at) {
        AssetId assetId = AssetId.of("11111111-1111-1111-1111-111111111111");
        return new DiscountPricingService().calculate(
                USER,
                "ride",
                Money.ofCents(10_000),
                null,
                List.of(new com.marketing.aggregation.pricing.domain.model.PricingBenefit(
                        assetId,
                        BenefitType.COUPON,
                        "满 100 减 20",
                        DiscountRule.fixed(2_000),
                        Money.ofCents(5_000),
                        "ride",
                        at.minus(1, ChronoUnit.HOURS),
                        at.plus(1, ChronoUnit.DAYS),
                        AssetStatus.AVAILABLE)),
                at,
                Duration.ofMinutes(15));
    }
}
