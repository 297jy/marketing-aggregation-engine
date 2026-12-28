package com.marketing.aggregation.shared.domain;

public record LedgerId(String value) {

    public LedgerId {
        value = Ids.requireUuid(value, "ledgerId");
    }

    public static LedgerId newId() {
        return new LedgerId(Ids.newUuid());
    }

    public static LedgerId of(String value) {
        return new LedgerId(value);
    }
}
