package com.marketing.aggregation.shared.domain;

import java.util.Objects;

/**
 * 人民币金额，以分为最小单位，避免浮点误差。
 */
public record Money(long cents) implements Comparable<Money> {

    public Money {
        if (cents < 0) {
            throw new IllegalArgumentException("money cents must not be negative");
        }
    }

    public static Money zero() {
        return new Money(0);
    }

    public static Money ofCents(long cents) {
        return new Money(cents);
    }

    public Money plus(Money other) {
        Objects.requireNonNull(other, "other");
        return new Money(Math.addExact(cents, other.cents));
    }

    /**
     * 相减；结果不能为负，调用方必须先判断余额/优惠额是否足够。
     */
    public Money minus(Money other) {
        Objects.requireNonNull(other, "other");
        if (other.cents > cents) {
            throw new IllegalArgumentException("money subtraction would be negative");
        }
        return new Money(cents - other.cents);
    }

    public boolean isZero() {
        return cents == 0;
    }

    public boolean isPositive() {
        return cents > 0;
    }

    public boolean isLessThan(Money other) {
        return cents < other.cents;
    }

    public boolean isGreaterThanOrEqualTo(Money other) {
        return cents >= other.cents;
    }

    @Override
    public int compareTo(Money other) {
        return Long.compare(cents, other.cents);
    }
}
