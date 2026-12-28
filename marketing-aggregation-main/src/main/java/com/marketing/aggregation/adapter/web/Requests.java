package com.marketing.aggregation.adapter.web;

import com.marketing.aggregation.shared.domain.BenefitType;
import com.marketing.aggregation.shared.domain.DiscountRule;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/**
 * HTTP 入站请求对象，只做协议层校验；业务不变量仍由领域层与用例层保护。
 */
public final class Requests {

    private Requests() {
    }

    public record IssueBenefitRequest(
            @NotBlank @Size(max = 64) String ownerId,
            @NotNull BenefitType type,
            @NotBlank @Size(max = 128) String title,
            @NotNull DiscountRule rule,
            @PositiveOrZero long minimumSpendCents,
            @NotBlank @Size(max = 64) String productLine,
            @NotNull Instant validFrom,
            @NotNull Instant validUntil) {
    }

    public record CalculateQuoteRequest(
            @NotBlank @Size(max = 64) String userId,
            @NotBlank @Size(max = 64) String productLine,
            @Positive long originalAmountCents,
            String benefitId) {
    }

    public record RechargeRequest(
            @NotBlank String quoteId,
            @NotBlank @Size(max = 64) String orderId,
            @NotBlank @Size(max = 128) String idempotencyKey) {
    }

    public record LedgerActionRequest(
            @NotBlank @Size(max = 128) String idempotencyKey,
            @Size(max = 512) String reason) {
    }

}
