package com.marketing.aggregation.pricing.domain.model;

import com.marketing.aggregation.shared.domain.AssetId;
import com.marketing.aggregation.shared.domain.AssetStatus;
import com.marketing.aggregation.shared.domain.BenefitType;
import com.marketing.aggregation.shared.domain.DiscountRule;
import com.marketing.aggregation.shared.domain.Money;
import java.time.Instant;
import java.util.Objects;

/**
 * 定价上下文看到的权益快照，不依赖 asset 上下文聚合，避免跨上下文领域耦合。
 */
public record PricingBenefit(
        AssetId id,
        BenefitType type,
        String title,
        DiscountRule rule,
        Money minimumSpend,
        String productLine,
        Instant validFrom,
        Instant validUntil,
        AssetStatus status) {

    public PricingBenefit {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(rule, "rule");
        Objects.requireNonNull(minimumSpend, "minimumSpend");
        Objects.requireNonNull(productLine, "productLine");
        Objects.requireNonNull(validFrom, "validFrom");
        Objects.requireNonNull(validUntil, "validUntil");
        Objects.requireNonNull(status, "status");
    }
}
