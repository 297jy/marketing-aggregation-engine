package com.marketingdiscount.asset.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.marketingdiscount.shared.domain.AssetId;
import com.marketingdiscount.shared.domain.AssetStatus;
import com.marketingdiscount.shared.domain.BenefitType;
import com.marketingdiscount.shared.domain.BusinessException;
import com.marketingdiscount.shared.domain.DiscountRule;
import com.marketingdiscount.shared.domain.ErrorCode;
import com.marketingdiscount.shared.domain.Money;
import com.marketingdiscount.shared.domain.UserId;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;

class DiscountAssetTest {

    private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");
    private static final UserId OWNER = UserId.of("user-asset-test");

    @Test
    void lockedBenefitCanBeConsumedAfterItsOwnValidityWindow() {
        DiscountAsset asset = issue(NOW.minus(1, ChronoUnit.DAYS), NOW.plus(10, ChronoUnit.MINUTES));

        asset.lock("quote-1", NOW);
        asset.consume("quote-1", NOW.plus(2, ChronoUnit.DAYS));

        assertEquals(AssetStatus.USED, asset.getStatus());
        assertEquals("quote-1", asset.getUsedReference());
        assertNull(asset.getLockReference());

        asset.restoreAfterRefund("quote-1", NOW.plus(2, ChronoUnit.DAYS));
        assertEquals(AssetStatus.EXPIRED, asset.getStatus());
    }

    @Test
    void refundBeforeExpiryMakesBenefitAvailableAgain() {
        DiscountAsset asset = issue(NOW.minus(1, ChronoUnit.DAYS), NOW.plus(1, ChronoUnit.DAYS));
        asset.lock("quote-1", NOW);
        asset.consume("quote-1", NOW);

        asset.restoreAfterRefund("quote-1", NOW.plus(1, ChronoUnit.HOURS));

        assertEquals(AssetStatus.AVAILABLE, asset.getStatus());
        assertNull(asset.getUsedReference());
    }

    @Test
    void sameQuoteCanLockTwiceButAnotherQuoteCannotStealTheLock() {
        DiscountAsset asset = issue(NOW.minus(1, ChronoUnit.DAYS), NOW.plus(1, ChronoUnit.DAYS));

        asset.lock("quote-1", NOW);
        asset.lock("quote-1", NOW.plusSeconds(1));
        BusinessException error = assertThrows(BusinessException.class,
                () -> asset.lock("quote-2", NOW.plusSeconds(2)));

        assertEquals(ErrorCode.ASSET_NOT_AVAILABLE, error.code());
        assertEquals(AssetStatus.LOCKED, asset.getStatus());
    }

    @Test
    void revokeReleasesLockAndWrongReferenceCannotConsumeIt() {
        DiscountAsset asset = issue(NOW.minus(1, ChronoUnit.DAYS), NOW.plus(1, ChronoUnit.DAYS));
        asset.lock("quote-1", NOW);

        assertCode(ErrorCode.ASSET_NOT_AVAILABLE, () -> asset.consume("quote-2", NOW));
        assertCode(ErrorCode.ASSET_NOT_AVAILABLE, () -> asset.release("quote-2", NOW));
        asset.release("quote-1", NOW);

        assertEquals(AssetStatus.AVAILABLE, asset.getStatus());
        assertNull(asset.getLockReference());
        assertCode(ErrorCode.ASSET_NOT_AVAILABLE, () -> asset.consume("quote-1", NOW));
    }

    @Test
    void expiredOrNotYetValidBenefitCannotBeLocked() {
        DiscountAsset expired = issue(NOW.minus(2, ChronoUnit.DAYS), NOW.minus(1, ChronoUnit.DAYS));
        DiscountAsset future = issue(NOW.plus(1, ChronoUnit.DAYS), NOW.plus(2, ChronoUnit.DAYS));

        assertCode(ErrorCode.ASSET_EXPIRED, () -> expired.lock("quote-1", NOW));
        assertCode(ErrorCode.ASSET_NOT_YET_VALID, () -> future.lock("quote-2", NOW));
        assertEquals(AssetStatus.EXPIRED, expired.effectiveStatus(NOW));
        assertEquals(AssetStatus.AVAILABLE, future.effectiveStatus(NOW));
    }

    private DiscountAsset issue(Instant from, Instant until) {
        return DiscountAsset.issue(
                AssetId.newId(),
                OWNER,
                BenefitType.COUPON,
                "满 50 减 10",
                DiscountRule.fixed(1_000),
                Money.ofCents(5_000),
                "ride",
                from,
                until,
                NOW);
    }

    private static void assertCode(ErrorCode expected, org.junit.jupiter.api.function.Executable executable) {
        BusinessException error = assertThrows(BusinessException.class, executable);
        assertEquals(expected, error.code());
    }
}
