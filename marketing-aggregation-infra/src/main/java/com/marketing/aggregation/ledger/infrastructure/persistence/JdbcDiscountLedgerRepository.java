package com.marketing.aggregation.ledger.infrastructure.persistence;

import com.marketing.aggregation.ledger.domain.model.DiscountLedger;
import com.marketing.aggregation.ledger.domain.model.LedgerEntry;
import com.marketing.aggregation.ledger.domain.repository.DiscountLedgerRepository;
import com.marketing.aggregation.pricing.domain.model.AppliedDiscount;
import com.marketing.aggregation.shared.domain.AssetId;
import com.marketing.aggregation.shared.domain.BenefitType;
import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.DiscountKind;
import com.marketing.aggregation.shared.domain.DiscountRule;
import com.marketing.aggregation.shared.domain.ErrorCode;
import com.marketing.aggregation.shared.domain.IdempotencyKey;
import com.marketing.aggregation.shared.domain.LedgerId;
import com.marketing.aggregation.shared.domain.LedgerStatus;
import com.marketing.aggregation.shared.domain.Money;
import com.marketing.aggregation.shared.domain.OrderId;
import com.marketing.aggregation.shared.domain.QuoteId;
import com.marketing.aggregation.shared.domain.UserId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcDiscountLedgerRepository implements DiscountLedgerRepository {

    private static final String SELECT_HEADER = """
            SELECT id, order_id, quote_id, owner_id, product_line, original_amount_cents,
                   discount_amount_cents, payable_amount_cents, status, created_at, updated_at
            FROM discount_ledgers
            """;

    private final JdbcTemplate jdbc;

    public JdbcDiscountLedgerRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<DiscountLedger> findById(LedgerId ledgerId) {
        return findOne("id", ledgerId.value(), false);
    }

    @Override
    public Optional<DiscountLedger> findByOrderId(OrderId orderId) {
        return findOne("order_id", orderId.value(), false);
    }

    @Override
    public Optional<DiscountLedger> findByOrderIdForUpdate(OrderId orderId) {
        return findOne("order_id", orderId.value(), true);
    }

    @Override
    public Optional<DiscountLedger> findByQuoteId(QuoteId quoteId) {
        return findOne("quote_id", quoteId.value(), false);
    }

    private Optional<DiscountLedger> findOne(String whereColumn, String value, boolean forUpdate) {
        String sql = SELECT_HEADER + " WHERE " + whereColumn + " = ?" + (forUpdate ? " FOR UPDATE" : "");
        List<LedgerHeader> found = jdbc.query(sql, (rs, rowNum) -> mapHeader(rs), value);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        LedgerHeader header = found.getFirst();
        return Optional.of(DiscountLedger.rehydrate(
                header.id(),
                header.orderId(),
                header.quoteId(),
                header.userId(),
                header.productLine(),
                header.originalAmount(),
                header.discountAmount(),
                header.payableAmount(),
                loadItems(header.id()),
                header.status(),
                loadEntries(header.id()),
                header.createdAt(),
                header.updatedAt()));
    }

    @Override
    public void insert(DiscountLedger ledger) {
        try {
            jdbc.update("""
                            INSERT INTO discount_ledgers
                                (id, order_id, quote_id, owner_id, product_line, original_amount_cents,
                                 discount_amount_cents, payable_amount_cents, status, created_at, updated_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                    ledger.getId().value(),
                    ledger.getOrderId().value(),
                    ledger.getQuoteId().value(),
                    ledger.getUserId().value(),
                    ledger.getProductLine(),
                    ledger.getOriginalAmount().cents(),
                    ledger.getDiscountAmount().cents(),
                    ledger.getPayableAmount().cents(),
                    ledger.getStatus().name(),
                    Timestamp.from(ledger.getCreatedAt()),
                    Timestamp.from(ledger.getUpdatedAt()));
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(ErrorCode.ORDER_ALREADY_RECHARGED,
                    "order or quote already has a discount ledger");
        }
        int itemOrder = 0;
        for (AppliedDiscount item : ledger.getAppliedDiscounts()) {
            jdbc.update("""
                            INSERT INTO discount_ledger_items
                                (ledger_id, item_order, asset_id, asset_type, title, rule_kind, rule_value,
                                 max_discount_cents, discount_amount_cents)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                    ledger.getId().value(),
                    itemOrder++,
                    item.assetId().value(),
                    item.assetType().name(),
                    item.title(),
                    item.rule().kind().name(),
                    item.rule().value(),
                    item.rule().maxDiscountCents(),
                    item.discountAmount().cents());
        }
        for (LedgerEntry entry : ledger.getEntries()) {
            insertEntry(ledger.getId(), entry);
        }
    }

    @Override
    public void update(DiscountLedger ledger) {
        Integer persistedEntries = jdbc.queryForObject(
                "SELECT COALESCE(MAX(sequence_no), 0) FROM discount_ledger_entries WHERE ledger_id = ?",
                Integer.class,
                ledger.getId().value());
        int updated = jdbc.update("""
                        UPDATE discount_ledgers SET status = ?, updated_at = ? WHERE id = ?
                        """,
                ledger.getStatus().name(),
                Timestamp.from(ledger.getUpdatedAt()),
                ledger.getId().value());
        if (updated != 1) {
            throw new BusinessException(ErrorCode.CONCURRENT_MODIFICATION,
                    "discount ledger disappeared while updating: " + ledger.getId().value());
        }
        int lastPersisted = persistedEntries == null ? 0 : persistedEntries;
        for (LedgerEntry entry : ledger.getEntries()) {
            if (entry.sequence() > lastPersisted) {
                insertEntry(ledger.getId(), entry);
            }
        }
    }

    private void insertEntry(LedgerId ledgerId, LedgerEntry entry) {
        jdbc.update("""
                        INSERT INTO discount_ledger_entries
                            (ledger_id, sequence_no, entry_type, idempotency_key, reason, occurred_at)
                        VALUES (?, ?, ?, ?, ?, ?)
                        """,
                ledgerId.value(),
                entry.sequence(),
                entry.type().name(),
                entry.idempotencyKey().value(),
                entry.reason(),
                Timestamp.from(entry.occurredAt()));
    }

    private LedgerHeader mapHeader(ResultSet rs) throws SQLException {
        return new LedgerHeader(
                LedgerId.of(rs.getString("id")),
                OrderId.of(rs.getString("order_id")),
                QuoteId.of(rs.getString("quote_id")),
                UserId.of(rs.getString("owner_id")),
                rs.getString("product_line"),
                Money.ofCents(rs.getLong("original_amount_cents")),
                Money.ofCents(rs.getLong("discount_amount_cents")),
                Money.ofCents(rs.getLong("payable_amount_cents")),
                LedgerStatus.valueOf(rs.getString("status")),
                instant(rs, "created_at"),
                instant(rs, "updated_at"));
    }

    private List<AppliedDiscount> loadItems(LedgerId ledgerId) {
        return jdbc.query("""
                        SELECT asset_id, asset_type, title, rule_kind, rule_value, max_discount_cents,
                               discount_amount_cents
                        FROM discount_ledger_items WHERE ledger_id = ? ORDER BY item_order
                        """,
                (rs, rowNum) -> {
                    long maxDiscount = rs.getLong("max_discount_cents");
                    Long maxDiscountOrNull = rs.wasNull() ? null : maxDiscount;
                    DiscountRule rule = new DiscountRule(
                            DiscountKind.valueOf(rs.getString("rule_kind")),
                            rs.getLong("rule_value"),
                            maxDiscountOrNull);
                    return new AppliedDiscount(
                            AssetId.of(rs.getString("asset_id")),
                            BenefitType.valueOf(rs.getString("asset_type")),
                            rs.getString("title"),
                            rule,
                            Money.ofCents(rs.getLong("discount_amount_cents")));
                },
                ledgerId.value());
    }

    private List<LedgerEntry> loadEntries(LedgerId ledgerId) {
        return jdbc.query("""
                        SELECT sequence_no, entry_type, idempotency_key, reason, occurred_at
                        FROM discount_ledger_entries WHERE ledger_id = ? ORDER BY sequence_no
                        """,
                (rs, rowNum) -> new LedgerEntry(
                        rs.getInt("sequence_no"),
                        LedgerStatus.valueOf(rs.getString("entry_type")),
                        IdempotencyKey.of(rs.getString("idempotency_key")),
                        rs.getString("reason"),
                        instant(rs, "occurred_at")),
                ledgerId.value());
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private record LedgerHeader(
            LedgerId id,
            OrderId orderId,
            QuoteId quoteId,
            UserId userId,
            String productLine,
            Money originalAmount,
            Money discountAmount,
            Money payableAmount,
            LedgerStatus status,
            Instant createdAt,
            Instant updatedAt) {
    }
}
