package com.marketing.aggregation.ledger.domain.model;

import com.marketing.aggregation.pricing.domain.model.AppliedDiscount;
import com.marketing.aggregation.pricing.domain.model.DiscountQuote;
import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.ErrorCode;
import com.marketing.aggregation.shared.domain.IdempotencyKey;
import com.marketing.aggregation.shared.domain.Ids;
import com.marketing.aggregation.shared.domain.LedgerId;
import com.marketing.aggregation.shared.domain.LedgerStatus;
import com.marketing.aggregation.shared.domain.Money;
import com.marketing.aggregation.shared.domain.OrderId;
import com.marketing.aggregation.shared.domain.QuoteId;
import com.marketing.aggregation.shared.domain.UserId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 优惠流水聚合根：把报价时固化的优惠快照落到订单，并记录充值（锁定）、撤销、支付、退款的状态迁移。
 *
 * <p>状态机：RECHARGED -> REVOKED | PAID；PAID -> REFUNDED。
 * 状态只会前进，历史通过追加明细保留。支付不再重新计算优惠，因此“预估时券有效、完单时已过期”不会改变已充值订单的价格。</p>
 */
public final class DiscountLedger {

    private final LedgerId id;
    private final OrderId orderId;
    private final QuoteId quoteId;
    private final UserId userId;
    private final String productLine;
    private final Money originalAmount;
    private final Money discountAmount;
    private final Money payableAmount;
    private final List<AppliedDiscount> appliedDiscounts;
    private final Instant createdAt;

    private LedgerStatus status;
    private final List<LedgerEntry> entries;
    private Instant updatedAt;

    private DiscountLedger(
            LedgerId id,
            OrderId orderId,
            QuoteId quoteId,
            UserId userId,
            String productLine,
            Money originalAmount,
            Money discountAmount,
            Money payableAmount,
            List<AppliedDiscount> appliedDiscounts,
            LedgerStatus status,
            List<LedgerEntry> entries,
            Instant createdAt,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.orderId = Objects.requireNonNull(orderId, "orderId");
        this.quoteId = Objects.requireNonNull(quoteId, "quoteId");
        this.userId = Objects.requireNonNull(userId, "userId");
        this.productLine = productLine;
        this.originalAmount = Objects.requireNonNull(originalAmount, "originalAmount");
        this.discountAmount = Objects.requireNonNull(discountAmount, "discountAmount");
        this.payableAmount = Objects.requireNonNull(payableAmount, "payableAmount");
        this.appliedDiscounts = List.copyOf(appliedDiscounts);
        this.status = Objects.requireNonNull(status, "status");
        this.entries = new ArrayList<>(entries);
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public static DiscountLedger recharge(
            DiscountQuote quote,
            OrderId orderId,
            IdempotencyKey idempotencyKey,
            Instant now) {
        Objects.requireNonNull(quote, "quote");
        Objects.requireNonNull(now, "now");
        if (quote.isExpiredAt(now)) {
            throw new BusinessException(ErrorCode.QUOTE_EXPIRED, "quote has expired: " + quote.id().value());
        }
        LedgerEntry entry = new LedgerEntry(
                1, LedgerStatus.RECHARGED, idempotencyKey, "ORDER_DISPATCHED", now);
        return new DiscountLedger(
                LedgerId.newId(),
                orderId,
                quote.id(),
                quote.userId(),
                quote.productLine(),
                quote.originalAmount(),
                quote.discountAmount(),
                quote.payableAmount(),
                quote.appliedDiscounts(),
                LedgerStatus.RECHARGED,
                List.of(entry),
                now,
                now);
    }

    /**
     * 仅供仓储重建聚合。
     */
    public static DiscountLedger rehydrate(
            LedgerId id,
            OrderId orderId,
            QuoteId quoteId,
            UserId userId,
            String productLine,
            Money originalAmount,
            Money discountAmount,
            Money payableAmount,
            List<AppliedDiscount> appliedDiscounts,
            LedgerStatus status,
            List<LedgerEntry> entries,
            Instant createdAt,
            Instant updatedAt) {
        return new DiscountLedger(
                id, orderId, quoteId, userId, productLine, originalAmount, discountAmount, payableAmount,
                appliedDiscounts, status, entries, createdAt, updatedAt);
    }

    /**
     * @return true 表示发生状态迁移；false 表示同一幂等键重放，调用方不得再次释放资产。
     */
    public boolean revoke(IdempotencyKey key, String reason, Instant now) {
        if (alreadyApplied(key, LedgerStatus.REVOKED)) {
            return false;
        }
        requireStatus(LedgerStatus.RECHARGED, "revoke");
        append(LedgerStatus.REVOKED, key, reason, now);
        return true;
    }

    public boolean pay(IdempotencyKey key, Instant now) {
        if (alreadyApplied(key, LedgerStatus.PAID)) {
            return false;
        }
        requireStatus(LedgerStatus.RECHARGED, "pay");
        append(LedgerStatus.PAID, key, null, now);
        return true;
    }

    /**
     * 本版本只支持整单退款；退款后是否还能用券取决于券当时是否仍在有效期内。
     */
    public boolean refund(IdempotencyKey key, String reason, Instant now) {
        if (alreadyApplied(key, LedgerStatus.REFUNDED)) {
            return false;
        }
        requireStatus(LedgerStatus.PAID, "refund");
        append(LedgerStatus.REFUNDED, key, reason == null || reason.isBlank() ? "FULL_REFUND" : reason, now);
        return true;
    }

    private boolean alreadyApplied(IdempotencyKey key, LedgerStatus expectedType) {
        Optional<LedgerEntry> existing = entries.stream()
                .filter(entry -> entry.idempotencyKey().equals(key))
                .findFirst();
        if (existing.isEmpty()) {
            return false;
        }
        if (existing.get().type() != expectedType) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_REUSED,
                    "idempotency key was already used for " + existing.get().type() + ": " + key.value());
        }
        return true;
    }

    private void requireStatus(LedgerStatus expected, String action) {
        if (status != expected) {
            throw new BusinessException(ErrorCode.LEDGER_STATE_CONFLICT,
                    "cannot " + action + " ledger in status " + status + ": " + id.value());
        }
    }

    private void append(LedgerStatus newStatus, IdempotencyKey key, String reason, Instant now) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(now, "now");
        String normalizedReason = reason == null || reason.isBlank() ? null : reason.trim();
        if (normalizedReason != null && normalizedReason.length() > 512) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "reason must be at most 512 characters");
        }
        this.entries.add(new LedgerEntry(entries.size() + 1, newStatus, key, normalizedReason, now));
        this.status = newStatus;
        this.updatedAt = now;
    }

    public LedgerId getId() {
        return id;
    }

    public OrderId getOrderId() {
        return orderId;
    }

    public QuoteId getQuoteId() {
        return quoteId;
    }

    public UserId getUserId() {
        return userId;
    }

    public String getProductLine() {
        return productLine;
    }

    public Money getOriginalAmount() {
        return originalAmount;
    }

    public Money getDiscountAmount() {
        return discountAmount;
    }

    public Money getPayableAmount() {
        return payableAmount;
    }

    public List<AppliedDiscount> getAppliedDiscounts() {
        return List.copyOf(appliedDiscounts);
    }

    public LedgerStatus getStatus() {
        return status;
    }

    public List<LedgerEntry> getEntries() {
        return List.copyOf(entries);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
