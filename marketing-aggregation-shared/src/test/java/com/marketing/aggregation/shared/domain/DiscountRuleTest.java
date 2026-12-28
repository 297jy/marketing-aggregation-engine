package com.marketing.aggregation.shared.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class DiscountRuleTest {

    @Test
    void fixedDiscountIsCappedByOriginalAmount() {
        DiscountRule rule = DiscountRule.fixed(2_000);

        assertEquals(Money.ofCents(2_000), rule.discountFor(Money.ofCents(8_000)));
        assertEquals(Money.ofCents(1_500), rule.discountFor(Money.ofCents(1_500)));
    }

    @Test
    void percentageDiscountUsesHalfUpRoundingAndOptionalCap() {
        DiscountRule rule = DiscountRule.percentageOff(1_500, null);

        assertEquals(Money.ofCents(300), rule.discountFor(Money.ofCents(1_999)));
        assertEquals(Money.ofCents(2_000), DiscountRule.percentageOff(5_000, 2_000L)
                .discountFor(Money.ofCents(10_000)));
    }

    @Test
    void fullPercentageDiscountNeverExceedsOriginalAmount() {
        assertEquals(Money.ofCents(999), DiscountRule.percentageOff(10_000, null)
                .discountFor(Money.ofCents(999)));
    }

    @Test
    void invalidRuleValuesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> DiscountRule.fixed(0));
        assertThrows(IllegalArgumentException.class, () -> DiscountRule.percentageOff(10_001, null));
        assertThrows(IllegalArgumentException.class, () -> new DiscountRule(DiscountKind.FIXED_AMOUNT, 100, 10L));
        assertThrows(IllegalArgumentException.class, () -> DiscountRule.percentageOff(1000, 0L));
    }

    @Test
    void moneyRejectsNegativeValuesAndOverdraft() {
        assertThrows(IllegalArgumentException.class, () -> new Money(-1));
        assertThrows(IllegalArgumentException.class, () -> Money.ofCents(100).minus(Money.ofCents(101)));
    }
}
