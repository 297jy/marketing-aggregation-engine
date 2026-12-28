package com.marketing.aggregation.shared.domain;

public record UserId(String value) {

    public UserId {
        value = Ids.requireText(value, "userId", 64);
    }

    public static UserId of(String value) {
        return new UserId(value);
    }
}
