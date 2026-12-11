package cn.tolim.righthand.domain.billing;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BillingLimitTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-12-11T01:00:00Z");

    @Test
    void normalizesTheAmountToTheMoneyScale() {
        BillingLimit limit = limit("10.505");

        assertEquals(new BigDecimal("10.51"), limit.amount());
        assertEquals(1051L, limit.amountMinor());
    }

    @Test
    void rejectsANonPositiveAmount() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> limit("0")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> limit("-0.01")).errorCode());
    }

    @Test
    void rejectsAnAmountWiderThanTheStoredNumericPrecision() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> limit("10000000000000000.00")).errorCode());
    }

    @Test
    void rejectsMissingComponents() {
        Id limitId = Id.generate();
        Id walletId = Id.generate();
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new BillingLimit(null, walletId, BillingPeriod.DAILY, BigDecimal.ONE, CREATED_AT,
                        UPDATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new BillingLimit(limitId, null, BillingPeriod.DAILY, BigDecimal.ONE, CREATED_AT,
                        UPDATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new BillingLimit(limitId, walletId, null, BigDecimal.ONE, CREATED_AT, UPDATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new BillingLimit(limitId, walletId, BillingPeriod.DAILY, null, CREATED_AT,
                        UPDATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new BillingLimit(limitId, walletId, BillingPeriod.DAILY, BigDecimal.ONE, null,
                        UPDATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new BillingLimit(limitId, walletId, BillingPeriod.DAILY, BigDecimal.ONE, CREATED_AT,
                        null)).errorCode());
    }

    @Test
    void staysWithinTheLimitWhenSpentAndScheduledReachItExactly() {
        BillingLimit limit = limit("10.00");

        assertFalse(limit.wouldExceed(800L, 200L));
        assertFalse(limit.wouldExceed(0L, 1000L));
        assertFalse(limit.wouldExceed(1000L, 0L));
    }

    @Test
    void exceedsTheLimitWhenScheduledAmountPassesTheRemainingRoom() {
        BillingLimit limit = limit("10.00");

        assertTrue(limit.wouldExceed(800L, 201L));
        assertTrue(limit.wouldExceed(1000L, 1L));
        assertTrue(limit.wouldExceed(1200L, 0L));
        assertTrue(limit.wouldExceed(0L, 1001L));
    }

    @Test
    void rejectsNegativeSpendCounters() {
        BillingLimit limit = limit("10.00");

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> limit.wouldExceed(-1L, 0L)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> limit.wouldExceed(0L, -1L)).errorCode());
    }

    @Test
    void equalityCoversEveryComponent() {
        Id limitId = Id.generate();
        Id walletId = Id.generate();
        BillingLimit limit = new BillingLimit(limitId, walletId, BillingPeriod.DAILY, new BigDecimal("10.00"),
                CREATED_AT, UPDATED_AT);
        BillingLimit same = new BillingLimit(limitId, walletId, BillingPeriod.DAILY, new BigDecimal("10"),
                CREATED_AT, UPDATED_AT);

        assertEquals(same, limit);
        assertEquals(same.hashCode(), limit.hashCode());
        assertFalse(limit.equals(new BillingLimit(limitId, walletId, BillingPeriod.DAILY,
                new BigDecimal("10.01"), CREATED_AT, UPDATED_AT)));
        assertFalse(limit.equals(new BillingLimit(limitId, walletId, BillingPeriod.WEEKLY,
                new BigDecimal("10.00"), CREATED_AT, UPDATED_AT)));
    }

    private static BillingLimit limit(String amount) {
        return new BillingLimit(Id.generate(), Id.generate(), BillingPeriod.DAILY, new BigDecimal(amount),
                CREATED_AT, UPDATED_AT);
    }
}
