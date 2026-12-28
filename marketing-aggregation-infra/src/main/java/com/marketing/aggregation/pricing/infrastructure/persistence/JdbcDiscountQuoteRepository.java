package com.marketing.aggregation.pricing.infrastructure.persistence;

import com.marketing.aggregation.pricing.domain.model.AppliedDiscount;
import com.marketing.aggregation.pricing.domain.model.DiscountQuote;
import com.marketing.aggregation.pricing.domain.repository.DiscountQuoteRepository;
import com.marketing.aggregation.shared.domain.AssetId;
import com.marketing.aggregation.shared.domain.BenefitType;
import com.marketing.aggregation.shared.domain.DiscountKind;
import com.marketing.aggregation.shared.domain.DiscountRule;
import com.marketing.aggregation.shared.domain.Money;
import com.marketing.aggregation.shared.domain.QuoteId;
import com.marketing.aggregation.shared.domain.UserId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcDiscountQuoteRepository implements DiscountQuoteRepository {

    private final JdbcTemplate jdbc;

    public JdbcDiscountQuoteRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<DiscountQuote> findById(QuoteId quoteId) {
        List<QuoteHeader> found = jdbc.query("""
                        SELECT id, owner_id, product_line, original_amount_cents, discount_amount_cents,
                               payable_amount_cents, calculated_at, expires_at
                        FROM discount_quotes WHERE id = ?
                        """,
                (rs, rowNum) -> new QuoteHeader(
                        UserId.of(rs.getString("owner_id")),
                        rs.getString("product_line"),
                        Money.ofCents(rs.getLong("original_amount_cents")),
                        Money.ofCents(rs.getLong("discount_amount_cents")),
                        Money.ofCents(rs.getLong("payable_amount_cents")),
                        instant(rs, "calculated_at"),
                        instant(rs, "expires_at")),
                quoteId.value());
        if (found.isEmpty()) {
            return Optional.empty();
        }
        QuoteHeader header = found.getFirst();
        return Optional.of(new DiscountQuote(
                quoteId,
                header.userId(),
                header.productLine(),
                header.originalAmount(),
                loadItems(quoteId),
                header.discountAmount(),
                header.payableAmount(),
                header.calculatedAt(),
                header.expiresAt()));
    }

    @Override
    public void insert(DiscountQuote quote) {
        jdbc.update("""
                        INSERT INTO discount_quotes
                            (id, owner_id, product_line, original_amount_cents, discount_amount_cents,
                             payable_amount_cents, calculated_at, expires_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                quote.id().value(),
                quote.userId().value(),
                quote.productLine(),
                quote.originalAmount().cents(),
                quote.discountAmount().cents(),
                quote.payableAmount().cents(),
                Timestamp.from(quote.calculatedAt()),
                Timestamp.from(quote.expiresAt()));
        int itemOrder = 0;
        for (AppliedDiscount item : quote.appliedDiscounts()) {
            jdbc.update("""
                            INSERT INTO discount_quote_items
                                (quote_id, item_order, asset_id, asset_type, title, rule_kind, rule_value,
                                 max_discount_cents, discount_amount_cents)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                    quote.id().value(),
                    itemOrder++,
                    item.assetId().value(),
                    item.assetType().name(),
                    item.title(),
                    item.rule().kind().name(),
                    item.rule().value(),
                    item.rule().maxDiscountCents(),
                    item.discountAmount().cents());
        }
    }

    private List<AppliedDiscount> loadItems(QuoteId quoteId) {
        return jdbc.query("""
                        SELECT asset_id, asset_type, title, rule_kind, rule_value, max_discount_cents,
                               discount_amount_cents
                        FROM discount_quote_items WHERE quote_id = ? ORDER BY item_order
                        """,
                (itemRs, rowNum) -> mapItem(itemRs),
                quoteId.value());
    }

    private static AppliedDiscount mapItem(ResultSet rs) throws SQLException {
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
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private record QuoteHeader(
            UserId userId,
            String productLine,
            Money originalAmount,
            Money discountAmount,
            Money payableAmount,
            Instant calculatedAt,
            Instant expiresAt) {
    }
}
