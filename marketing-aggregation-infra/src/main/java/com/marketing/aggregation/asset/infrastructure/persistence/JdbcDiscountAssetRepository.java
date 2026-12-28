package com.marketing.aggregation.asset.infrastructure.persistence;

import com.marketing.aggregation.asset.domain.model.DiscountAsset;
import com.marketing.aggregation.asset.domain.repository.DiscountAssetRepository;
import com.marketing.aggregation.shared.domain.AssetId;
import com.marketing.aggregation.shared.domain.AssetStatus;
import com.marketing.aggregation.shared.domain.BenefitType;
import com.marketing.aggregation.shared.domain.BusinessException;
import com.marketing.aggregation.shared.domain.DiscountKind;
import com.marketing.aggregation.shared.domain.DiscountRule;
import com.marketing.aggregation.shared.domain.ErrorCode;
import com.marketing.aggregation.shared.domain.Money;
import com.marketing.aggregation.shared.domain.UserId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcDiscountAssetRepository implements DiscountAssetRepository {

    private static final String SELECT_COLUMNS =
            "SELECT id, owner_id, type, title, rule_kind, rule_value, max_discount_cents, "
                    + "minimum_spend_cents, product_line, valid_from, valid_until, status, lock_ref, used_ref, "
                    + "created_at, updated_at FROM discount_assets";

    private static final RowMapper<DiscountAsset> ASSET_ROW_MAPPER = JdbcDiscountAssetRepository::mapAsset;

    private final JdbcTemplate jdbc;

    public JdbcDiscountAssetRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<DiscountAsset> findById(AssetId assetId) {
        return jdbc.query(SELECT_COLUMNS + " WHERE id = ?", ASSET_ROW_MAPPER, assetId.value())
                .stream().findFirst();
    }

    @Override
    public Optional<DiscountAsset> findByIdForUpdate(AssetId assetId) {
        return jdbc.query(SELECT_COLUMNS + " WHERE id = ? FOR UPDATE", ASSET_ROW_MAPPER, assetId.value())
                .stream().findFirst();
    }

    @Override
    public List<DiscountAsset> findByOwner(UserId ownerId, BenefitType type) {
        if (type == null) {
            return jdbc.query(SELECT_COLUMNS + " WHERE owner_id = ? ORDER BY valid_until, id",
                    ASSET_ROW_MAPPER, ownerId.value());
        }
        return jdbc.query(SELECT_COLUMNS + " WHERE owner_id = ? AND type = ? ORDER BY valid_until, id",
                ASSET_ROW_MAPPER, ownerId.value(), type.name());
    }

    @Override
    public void insert(DiscountAsset asset) {
        jdbc.update("""
                INSERT INTO discount_assets
                    (id, owner_id, type, title, rule_kind, rule_value, max_discount_cents,
                     minimum_spend_cents, product_line, valid_from, valid_until, status,
                     lock_ref, used_ref, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                asset.getId().value(),
                asset.getOwnerId().value(),
                asset.getType().name(),
                asset.getTitle(),
                asset.getRule().kind().name(),
                asset.getRule().value(),
                asset.getRule().maxDiscountCents(),
                asset.getMinimumSpend().cents(),
                asset.getProductLine(),
                Timestamp.from(asset.getValidFrom()),
                Timestamp.from(asset.getValidUntil()),
                asset.getStatus().name(),
                asset.getLockReference(),
                asset.getUsedReference(),
                Timestamp.from(asset.getCreatedAt()),
                Timestamp.from(asset.getUpdatedAt()));
    }

    @Override
    public void update(DiscountAsset asset) {
        int updated = jdbc.update("""
                        UPDATE discount_assets
                        SET status = ?, lock_ref = ?, used_ref = ?, updated_at = ?
                        WHERE id = ?
                        """,
                asset.getStatus().name(),
                asset.getLockReference(),
                asset.getUsedReference(),
                Timestamp.from(asset.getUpdatedAt()),
                asset.getId().value());
        if (updated != 1) {
            throw new BusinessException(ErrorCode.CONCURRENT_MODIFICATION,
                    "asset disappeared while updating: " + asset.getId().value());
        }
    }

    private static DiscountAsset mapAsset(ResultSet rs, int rowNum) throws SQLException {
        long maxDiscount = rs.getLong("max_discount_cents");
        Long maxDiscountOrNull = rs.wasNull() ? null : maxDiscount;
        DiscountRule rule = new DiscountRule(
                DiscountKind.valueOf(rs.getString("rule_kind")),
                rs.getLong("rule_value"),
                maxDiscountOrNull);
        return DiscountAsset.rehydrate(
                AssetId.of(rs.getString("id")),
                UserId.of(rs.getString("owner_id")),
                BenefitType.valueOf(rs.getString("type")),
                rs.getString("title"),
                rule,
                Money.ofCents(rs.getLong("minimum_spend_cents")),
                rs.getString("product_line"),
                instant(rs, "valid_from"),
                instant(rs, "valid_until"),
                AssetStatus.valueOf(rs.getString("status")),
                rs.getString("lock_ref"),
                rs.getString("used_ref"),
                instant(rs, "created_at"),
                instant(rs, "updated_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
