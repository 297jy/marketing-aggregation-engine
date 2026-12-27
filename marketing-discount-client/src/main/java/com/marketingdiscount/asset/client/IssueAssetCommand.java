package com.marketingdiscount.asset.client;

import com.marketingdiscount.shared.domain.BenefitType;
import com.marketingdiscount.shared.domain.DiscountRule;
import com.marketingdiscount.shared.domain.UserId;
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
