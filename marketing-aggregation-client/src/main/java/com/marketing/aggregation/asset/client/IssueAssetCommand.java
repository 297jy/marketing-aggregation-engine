package com.marketing.aggregation.asset.client;

import com.marketing.aggregation.shared.domain.BenefitType;
import com.marketing.aggregation.shared.domain.DiscountRule;
import com.marketing.aggregation.shared.domain.UserId;
import java.time.Instant;
import java.util.Objects;

/**
 * 发放/充值一张用户权益资产。营销玩法发券也通过此契约进入资产上下文。
 */
public record IssueAssetCommand(
        UserId ownerId,
        BenefitType type,
        String title,
        DiscountRule rule,
        long minimumSpendCents,
        String productLine,
        Instant validFrom,
        Instant validUntil) {

    public IssueAssetCommand {
        Objects.requireNonNull(ownerId, "ownerId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(rule, "rule");
        Objects.requireNonNull(validFrom, "validFrom");
        Objects.requireNonNull(validUntil, "validUntil");
    }
}
