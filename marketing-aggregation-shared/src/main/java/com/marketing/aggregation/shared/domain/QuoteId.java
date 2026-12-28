package com.marketing.aggregation.shared.domain;

public record QuoteId(String value) {

    public QuoteId {
        value = Ids.requireUuid(value, "quoteId");
    }

    public static QuoteId newId() {
        return new QuoteId(Ids.newUuid());
    }

    public static QuoteId of(String value) {
        return new QuoteId(value);
    }
}
