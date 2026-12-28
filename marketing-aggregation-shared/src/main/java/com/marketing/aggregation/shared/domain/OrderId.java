package com.marketing.aggregation.shared.domain;

public record OrderId(String value) {

    public OrderId {
        value = Ids.requireText(value, "orderId", 64);
    }

    public static OrderId of(String value) {
        return new OrderId(value);
    }
}
