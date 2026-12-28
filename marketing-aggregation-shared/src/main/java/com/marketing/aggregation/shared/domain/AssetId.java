package com.marketing.aggregation.shared.domain;

public record AssetId(String value) {

    public AssetId {
        value = Ids.requireUuid(value, "assetId");
    }

    public static AssetId newId() {
        return new AssetId(Ids.newUuid());
    }

    public static AssetId of(String value) {
        return new AssetId(value);
    }
}
