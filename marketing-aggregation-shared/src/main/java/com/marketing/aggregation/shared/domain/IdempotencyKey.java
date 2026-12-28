package com.marketing.aggregation.shared.domain;

/**
 * 调用方生成的幂等键。同一条优惠流水内重复使用同一键重放同一动作必须无副作用。
 */
public record IdempotencyKey(String value) {

    public IdempotencyKey {
        value = Ids.requireText(value, "idempotencyKey", 128);
    }

    public static IdempotencyKey of(String value) {
        return new IdempotencyKey(value);
    }
}
