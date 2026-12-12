package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.id.TimeRange;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.domain.audit.AuditEvent;
import cn.tolim.righthand.domain.audit.AuditRepository;
import cn.tolim.righthand.domain.billing.BillingLimit;
import cn.tolim.righthand.domain.billing.BillingLimitRepository;
import cn.tolim.righthand.domain.billing.BillingPeriod;
import cn.tolim.righthand.domain.identity.PermissionCodes;
import cn.tolim.righthand.domain.notification.NotificationDraft;
import cn.tolim.righthand.domain.notification.NotificationPublisher;
import cn.tolim.righthand.domain.notification.NotificationType;
import cn.tolim.righthand.domain.usage.DailyTaskCount;
import cn.tolim.righthand.domain.usage.UsageQuery;
import cn.tolim.righthand.domain.usage.UsageSummary;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JdbcBillingServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final RecordingAuditRepository audit = new RecordingAuditRepository();
    private final RecordingBillingLimitRepository limits = new RecordingBillingLimitRepository();
    private final StubUsageQuery usageQuery = new StubUsageQuery();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final Id walletId = Id.generate();
    private final Id taskId = Id.generate();
    private final RecordingNotificationPublisher notifications = new RecordingNotificationPublisher();
    private final JdbcBillingService service = new JdbcBillingService(jdbc, audit, limits, usageQuery, clock,
            walletId, notifications);

    @Test
    void reserveInsertsAReservedLedgerRowAndDebitsTheWallet() {
        JdbcClient.StatementSpec wallet = statement();
        JdbcClient.StatementSpec hashExists = statement();
        JdbcClient.StatementSpec exists = statement();
        JdbcClient.StatementSpec debit = statement();
        JdbcClient.StatementSpec insert = statement();
        stubStatements(wallet, hashExists, exists, debit, insert);
        stubCurrency(wallet, Optional.of("CNY"));
        stubExists(hashExists, false);
        stubExists(exists, false);
        when(debit.update()).thenReturn(1);
        when(insert.update()).thenReturn(1);

        service.reserve(taskId, Money.of("12.34", "CNY"), "hash-1");

        UUID walletUuid = UUID.fromString(walletId.value());
        verify(insert).param(eq("ledgerId"), any(UUID.class));
        verify(insert).param("walletId", walletUuid);
        verify(insert).param("taskId", UUID.fromString(taskId.value()));
        verify(insert).param("amountMinor", 1234L);
        verify(insert).param("currency", "CNY");
        verify(insert).param("state", "RESERVED");
        verify(insert).param("requestHash", "hash-1", Types.VARCHAR);
        verify(insert).update();
        verify(debit).param("amount", 1234L);
        verify(debit).param("walletId", walletUuid);
        verify(debit).update();
        AuditEvent event = singleEvent();
        assertEquals(JdbcBillingService.EVENT_RESERVED, event.code());
        assertEquals(JdbcBillingService.SYSTEM_ACTOR, event.actorId());
        assertEquals(1234L, event.details().get("amountMinor"));
        assertEquals(taskId.value(), event.details().get("taskId"));
        assertEquals("hash-1", event.details().get("requestHash"));
        assertEquals("RESERVED", event.details().get("state"));
    }

    @Test
    void reserveIsANoOpWhenTheRequestHashWasAlreadyReserved() {
        JdbcClient.StatementSpec wallet = statement();
        JdbcClient.StatementSpec hashExists = statement();
        stubStatements(wallet, hashExists);
        stubCurrency(wallet, Optional.of("CNY"));
        stubExists(hashExists, true);

        service.reserve(taskId, Money.of("1.00", "CNY"), "hash-1");

        verify(hashExists).param("requestHash", "hash-1");
        verify(jdbc, times(2)).sql(anyString());
        assertEquals(List.of(), audit.events);
    }

    @Test
    void reserveRejectsASecondTaskWhenTheSameTaskIdUsesAnotherRequestHash() {
        JdbcClient.StatementSpec wallet = statement();
        JdbcClient.StatementSpec hashExists = statement();
        JdbcClient.StatementSpec exists = statement();
        stubStatements(wallet, hashExists, exists);
        stubCurrency(wallet, Optional.of("CNY"));
        stubExists(hashExists, false);
        stubExists(exists, true);

        BizException exception = assertThrows(BizException.class,
                () -> service.reserve(taskId, Money.of("1.00", "CNY"), "hash-2"));

        assertEquals(OpsErrorCode.RESERVATION_EXISTS, exception.errorCode());
        verify(jdbc, times(3)).sql(anyString());
        assertEquals(List.of(), audit.events);
    }

    @Test
    void reserveRejectsAnAmountThatWouldExceedTheDailyLimit() {
        limits.add(limit(BillingPeriod.DAILY, "10.00"));
        usageQuery.spentMinor = 800L;
        JdbcClient.StatementSpec wallet = statement();
        JdbcClient.StatementSpec hashExists = statement();
        JdbcClient.StatementSpec exists = statement();
        stubStatements(wallet, hashExists, exists);
        stubCurrency(wallet, Optional.of("CNY"));
        stubExists(hashExists, false);
        stubExists(exists, false);

        BizException exception = assertThrows(BizException.class,
                () -> service.reserve(taskId, Money.of("3.00", "CNY"), "hash-1"));

        assertEquals(OpsErrorCode.QUOTA_EXCEEDED, exception.errorCode());
        assertEquals(List.of("DAILY", "10.00"), exception.arguments());
        assertEquals(new TimeRange(Instant.parse("2026-12-11T00:00:00Z"), Instant.parse("2026-12-12T00:00:00Z")),
                usageQuery.window);
        verify(jdbc, times(3)).sql(anyString());
        assertEquals(List.of(), audit.events);
    }

    @Test
    void reserveAllowsAnAmountThatReachesTheLimitExactly() {
        limits.add(limit(BillingPeriod.DAILY, "10.00"));
        usageQuery.spentMinor = 700L;
        JdbcClient.StatementSpec wallet = statement();
        JdbcClient.StatementSpec hashExists = statement();
        JdbcClient.StatementSpec exists = statement();
        JdbcClient.StatementSpec debit = statement();
        JdbcClient.StatementSpec insert = statement();
        stubStatements(wallet, hashExists, exists, debit, insert);
        stubCurrency(wallet, Optional.of("CNY"));
        stubExists(hashExists, false);
        stubExists(exists, false);
        when(debit.update()).thenReturn(1);
        when(insert.update()).thenReturn(1);

        service.reserve(taskId, Money.of("3.00", "CNY"), "hash-1");

        verify(debit).update();
        verify(insert).update();
        assertEquals(1, audit.events.size());
    }

    @Test
    void reserveRejectsWhenAnyConfiguredPeriodIsExceeded() {
        limits.add(limit(BillingPeriod.DAILY, "100.00"));
        limits.add(limit(BillingPeriod.MONTHLY, "20.00"));
        usageQuery.spentMinor = 1900L;
        JdbcClient.StatementSpec wallet = statement();
        JdbcClient.StatementSpec hashExists = statement();
        JdbcClient.StatementSpec exists = statement();
        stubStatements(wallet, hashExists, exists);
        stubCurrency(wallet, Optional.of("CNY"));
        stubExists(hashExists, false);
        stubExists(exists, false);

        BizException exception = assertThrows(BizException.class,
                () -> service.reserve(taskId, Money.of("2.00", "CNY"), "hash-1"));

        assertEquals(OpsErrorCode.QUOTA_EXCEEDED, exception.errorCode());
        assertEquals(List.of("MONTHLY", "20.00"), exception.arguments());
        assertEquals(2, usageQuery.spentCalls);
    }

    @Test
    void reserveReplayDoesNotConsultTheLimits() {
        limits.add(limit(BillingPeriod.DAILY, "0.01"));
        JdbcClient.StatementSpec wallet = statement();
        JdbcClient.StatementSpec hashExists = statement();
        stubStatements(wallet, hashExists);
        stubCurrency(wallet, Optional.of("CNY"));
        stubExists(hashExists, true);

        service.reserve(taskId, Money.of("1.00", "CNY"), "hash-1");

        assertEquals(0, usageQuery.spentCalls);
        assertEquals(List.of(), audit.events);
    }

    @Test
    void reserveReturnsTheWonReservationWhenAConcurrentReplayLosesTheInsertRace() {
        JdbcClient.StatementSpec wallet = statement();
        JdbcClient.StatementSpec hashExists = statement();
        JdbcClient.StatementSpec exists = statement();
        JdbcClient.StatementSpec debit = statement();
        JdbcClient.StatementSpec insert = statement();
        JdbcClient.StatementSpec credit = statement();
        JdbcClient.StatementSpec replayExists = statement();
        stubStatements(wallet, hashExists, exists, debit, insert, credit, replayExists);
        stubCurrency(wallet, Optional.of("CNY"));
        stubExists(hashExists, false);
        stubExists(exists, false);
        when(debit.update()).thenReturn(1);
        when(insert.update()).thenThrow(new DuplicateKeyException("duplicate request hash"));
        when(credit.update()).thenReturn(1);
        stubExists(replayExists, true);

        service.reserve(taskId, Money.of("1.00", "CNY"), "hash-1");

        verify(credit).param("amount", 100L);
        verify(credit).update();
        assertEquals(List.of(), audit.events);
    }

    @Test
    void reserveRejectsABlankRequestHashWithoutTouchingTheWallet() {
        BizException exception = assertThrows(BizException.class,
                () -> service.reserve(taskId, Money.of("1.00", "CNY"), " "));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        verify(jdbc, never()).sql(anyString());
    }

    @Test
    void reserveAllowsAnAbsentRequestHash() {
        JdbcClient.StatementSpec wallet = statement();
        JdbcClient.StatementSpec exists = statement();
        JdbcClient.StatementSpec debit = statement();
        JdbcClient.StatementSpec insert = statement();
        stubStatements(wallet, exists, debit, insert);
        stubCurrency(wallet, Optional.of("CNY"));
        stubExists(exists, false);
        when(debit.update()).thenReturn(1);
        when(insert.update()).thenReturn(1);

        service.reserve(taskId, Money.of("1.00", "CNY"), null);

        verify(insert).param("requestHash", null, Types.VARCHAR);
        assertFalse(singleEvent().details().containsKey("requestHash"));
    }

    @Test
    void reserveRejectsAnUnknownWallet() {
        JdbcClient.StatementSpec wallet = statement();
        stubStatements(wallet);
        stubCurrency(wallet, Optional.empty());

        BizException exception = assertThrows(BizException.class,
                () -> service.reserve(taskId, Money.of("1.00", "CNY"), "hash-1"));

        assertEquals(OpsErrorCode.WALLET_NOT_FOUND, exception.errorCode());
        verify(jdbc, times(1)).sql(anyString());
        assertEquals(List.of(), audit.events);
    }

    @Test
    void reserveRejectsACurrencyMismatch() {
        JdbcClient.StatementSpec wallet = statement();
        stubStatements(wallet);
        stubCurrency(wallet, Optional.of("USD"));

        BizException exception = assertThrows(BizException.class,
                () -> service.reserve(taskId, Money.of("1.00", "CNY"), "hash-1"));

        assertEquals(OpsErrorCode.INVALID_AMOUNT, exception.errorCode());
        verify(jdbc, times(1)).sql(anyString());
    }

    @Test
    void reserveRejectsInsufficientFundsWithoutRecordingAReservation() {
        JdbcClient.StatementSpec wallet = statement();
        JdbcClient.StatementSpec exists = statement();
        JdbcClient.StatementSpec debit = statement();
        stubStatements(wallet, exists, debit);
        stubCurrency(wallet, Optional.of("CNY"));
        stubExists(exists, false);
        when(debit.update()).thenReturn(0);

        BizException exception = assertThrows(BizException.class,
                () -> service.reserve(taskId, Money.of("1.00", "CNY"), null));

        assertEquals(OpsErrorCode.INSUFFICIENT_FUNDS, exception.errorCode());
        verify(jdbc, times(3)).sql(anyString());
        verify(debit).update();
        assertEquals(List.of(), audit.events);
    }

    @Test
    void reserveCreditsBackWhenTheLedgerInsertFails() {
        JdbcClient.StatementSpec wallet = statement();
        JdbcClient.StatementSpec exists = statement();
        JdbcClient.StatementSpec debit = statement();
        JdbcClient.StatementSpec insert = statement();
        JdbcClient.StatementSpec credit = statement();
        stubStatements(wallet, exists, debit, insert, credit);
        stubCurrency(wallet, Optional.of("CNY"));
        stubExists(exists, false);
        when(debit.update()).thenReturn(1);
        when(insert.update()).thenThrow(new DuplicateKeyException("duplicate key"));
        when(credit.update()).thenReturn(1);

        assertThrows(DuplicateKeyException.class, () -> service.reserve(taskId, Money.of("1.00", "CNY"), null));

        verify(credit).param("amount", 100L);
        verify(credit).update();
        assertEquals(List.of(), audit.events);
    }

    @Test
    void settleRefundsTheUnusedReservation() {
        Id ledgerId = Id.generate();
        JdbcClient.StatementSpec wallet = statement();
        JdbcClient.StatementSpec reservation = statement();
        JdbcClient.StatementSpec ledger = statement();
        JdbcClient.StatementSpec refund = statement();
        stubStatements(reservation, wallet, ledger, refund);
        stubCurrency(wallet, Optional.of("CNY"));
        stubLedgerEntry(reservation, Optional.of(new LedgerEntry(ledgerId, 500L, LedgerState.RESERVED)));
        when(ledger.update()).thenReturn(1);
        when(refund.update()).thenReturn(1);

        service.settle(taskId, Money.of("3.00", "CNY"));

        verify(refund).param("amount", 200L);
        verify(refund).param("walletId", UUID.fromString(walletId.value()));
        verify(ledger).param("amountMinor", 300L);
        verify(ledger).param("state", "SETTLED");
        verify(ledger).param("ledgerId", UUID.fromString(ledgerId.value()));
        verify(ledger).update();
        AuditEvent event = singleEvent();
        assertEquals(JdbcBillingService.EVENT_SETTLED, event.code());
        assertEquals(300L, event.details().get("amountMinor"));
        assertEquals(300L, event.details().get("requestedAmountMinor"));
        assertEquals(false, event.details().get("capped"));
    }

    @Test
    void settleCapsTheChargeAtTheReservedAmount() {
        Id ledgerId = Id.generate();
        JdbcClient.StatementSpec reservation = statement();
        JdbcClient.StatementSpec wallet = statement();
        JdbcClient.StatementSpec ledger = statement();
        stubStatements(reservation, wallet, ledger);
        stubCurrency(wallet, Optional.of("CNY"));
        stubLedgerEntry(reservation, Optional.of(new LedgerEntry(ledgerId, 300L, LedgerState.RESERVED)));
        when(ledger.update()).thenReturn(1);

        service.settle(taskId, Money.of("5.00", "CNY"));

        verify(jdbc, times(3)).sql(anyString());
        verify(ledger).param("amountMinor", 300L);
        verify(ledger).param("state", "SETTLED");
        AuditEvent event = singleEvent();
        assertEquals(JdbcBillingService.EVENT_SETTLED, event.code());
        assertEquals(300L, event.details().get("amountMinor"));
        assertEquals(500L, event.details().get("requestedAmountMinor"));
        assertEquals(true, event.details().get("capped"));
    }

    @Test
    void settleKeepsTheWalletWhenTheAmountMatchesTheReservation() {
        Id ledgerId = Id.generate();
        JdbcClient.StatementSpec reservation = statement();
        JdbcClient.StatementSpec wallet = statement();
        JdbcClient.StatementSpec ledger = statement();
        stubStatements(reservation, wallet, ledger);
        stubCurrency(wallet, Optional.of("CNY"));
        stubLedgerEntry(reservation, Optional.of(new LedgerEntry(ledgerId, 500L, LedgerState.RESERVED)));
        when(ledger.update()).thenReturn(1);

        service.settle(taskId, Money.of("5.00", "CNY"));

        verify(jdbc, times(3)).sql(anyString());
        verify(ledger).param("amountMinor", 500L);
    }

    @Test
    void settleIsANoOpWhenAlreadySettledWithTheSameAmount() {
        Id ledgerId = Id.generate();
        JdbcClient.StatementSpec reservation = statement();
        JdbcClient.StatementSpec wallet = statement();
        stubStatements(reservation, wallet);
        stubCurrency(wallet, Optional.of("CNY"));
        stubLedgerEntry(reservation, Optional.of(new LedgerEntry(ledgerId, 500L, LedgerState.SETTLED)));

        service.settle(taskId, Money.of("5.00", "CNY"));

        verify(jdbc, times(2)).sql(anyString());
        assertEquals(List.of(), audit.events);
    }

    @Test
    void settleRejectsAConflictingSettledAmount() {
        Id ledgerId = Id.generate();
        JdbcClient.StatementSpec reservation = statement();
        JdbcClient.StatementSpec wallet = statement();
        stubStatements(reservation, wallet);
        stubCurrency(wallet, Optional.of("CNY"));
        stubLedgerEntry(reservation, Optional.of(new LedgerEntry(ledgerId, 500L, LedgerState.SETTLED)));

        BizException exception = assertThrows(BizException.class,
                () -> service.settle(taskId, Money.of("3.00", "CNY")));

        assertEquals(OpsErrorCode.RESERVATION_EXISTS, exception.errorCode());
        assertEquals(List.of(), audit.events);
    }

    @Test
    void settleRejectsAReleasedReservation() {
        JdbcClient.StatementSpec reservation = statement();
        stubStatements(reservation);
        stubLedgerEntry(reservation, Optional.of(new LedgerEntry(Id.generate(), 500L, LedgerState.RELEASED)));

        BizException exception = assertThrows(BizException.class,
                () -> service.settle(taskId, Money.of("5.00", "CNY")));

        assertEquals(OpsErrorCode.RESERVATION_MISSING, exception.errorCode());
        verify(jdbc, times(1)).sql(anyString());
    }

    @Test
    void settleKeepsTheReservationWhenTheAmountIsUnknown() {
        Id ledgerId = Id.generate();
        JdbcClient.StatementSpec reservation = statement();
        stubStatements(reservation);
        stubLedgerEntry(reservation, Optional.of(new LedgerEntry(ledgerId, 500L, LedgerState.RESERVED)));

        service.settle(taskId, null);

        verify(jdbc, times(1)).sql(anyString());
        AuditEvent event = singleEvent();
        assertEquals(JdbcBillingService.EVENT_SETTLEMENT_HELD, event.code());
        assertEquals(500L, event.details().get("amountMinor"));
        assertEquals("settlement_amount_unknown", event.details().get("reason"));
    }

    @Test
    void settleRejectsAMissingReservation() {
        JdbcClient.StatementSpec reservation = statement();
        stubStatements(reservation);
        stubLedgerEntry(reservation, Optional.empty());

        BizException exception = assertThrows(BizException.class,
                () -> service.settle(taskId, Money.of("1.00", "CNY")));

        assertEquals(OpsErrorCode.RESERVATION_MISSING, exception.errorCode());
        verify(jdbc, times(1)).sql(anyString());
    }

    @Test
    void settleRejectsAConcurrentStateChange() {
        Id ledgerId = Id.generate();
        JdbcClient.StatementSpec reservation = statement();
        JdbcClient.StatementSpec wallet = statement();
        JdbcClient.StatementSpec ledger = statement();
        stubStatements(reservation, wallet, ledger);
        stubCurrency(wallet, Optional.of("CNY"));
        stubLedgerEntry(reservation, Optional.of(new LedgerEntry(ledgerId, 500L, LedgerState.RESERVED)));
        when(ledger.update()).thenReturn(0);

        BizException exception = assertThrows(BizException.class,
                () -> service.settle(taskId, Money.of("5.00", "CNY")));

        assertEquals(OpsErrorCode.RESERVATION_MISSING, exception.errorCode());
        assertEquals(List.of(), audit.events);
    }

    @Test
    void releaseRefundsTheReservedAmountAndMarksTheLedgerReleased() {
        Id ledgerId = Id.generate();
        JdbcClient.StatementSpec reservation = statement();
        JdbcClient.StatementSpec ledger = statement();
        JdbcClient.StatementSpec refund = statement();
        stubStatements(reservation, ledger, refund);
        stubLedgerEntry(reservation, Optional.of(new LedgerEntry(ledgerId, 500L, LedgerState.RESERVED)));
        when(ledger.update()).thenReturn(1);
        when(refund.update()).thenReturn(1);

        service.release(taskId);

        verify(refund).param("amount", 500L);
        verify(refund).param("walletId", UUID.fromString(walletId.value()));
        verify(ledger).param("state", "RELEASED");
        verify(ledger).param("ledgerId", UUID.fromString(ledgerId.value()));
        verify(ledger).update();
        AuditEvent event = singleEvent();
        assertEquals(JdbcBillingService.EVENT_RELEASED, event.code());
        assertEquals(JdbcBillingService.SYSTEM_ACTOR, event.actorId());
        assertEquals(500L, event.details().get("amountMinor"));
        assertEquals("RELEASED", event.details().get("state"));
    }

    @Test
    void releaseIsANoOpWhenAlreadyReleased() {
        JdbcClient.StatementSpec reservation = statement();
        stubStatements(reservation);
        stubLedgerEntry(reservation, Optional.of(new LedgerEntry(Id.generate(), 500L, LedgerState.RELEASED)));

        service.release(taskId);

        verify(jdbc, times(1)).sql(anyString());
        assertEquals(List.of(), audit.events);
    }

    @Test
    void releaseRejectsASettledReservation() {
        JdbcClient.StatementSpec reservation = statement();
        stubStatements(reservation);
        stubLedgerEntry(reservation, Optional.of(new LedgerEntry(Id.generate(), 500L, LedgerState.SETTLED)));

        BizException exception = assertThrows(BizException.class, () -> service.release(taskId));

        assertEquals(OpsErrorCode.RESERVATION_MISSING, exception.errorCode());
        verify(jdbc, times(1)).sql(anyString());
        assertEquals(List.of(), audit.events);
    }

    @Test
    void releaseRejectsAMissingReservation() {
        JdbcClient.StatementSpec reservation = statement();
        stubStatements(reservation);
        stubLedgerEntry(reservation, Optional.empty());

        BizException exception = assertThrows(BizException.class, () -> service.release(taskId));

        assertEquals(OpsErrorCode.RESERVATION_MISSING, exception.errorCode());
        verify(jdbc, times(1)).sql(anyString());
    }

    @Test
    void releaseDoesNotRefundWhenTheLedgerUpdateConflicts() {
        Id ledgerId = Id.generate();
        JdbcClient.StatementSpec reservation = statement();
        JdbcClient.StatementSpec ledger = statement();
        stubStatements(reservation, ledger);
        stubLedgerEntry(reservation, Optional.of(new LedgerEntry(ledgerId, 500L, LedgerState.RESERVED)));
        when(ledger.update()).thenReturn(0);

        BizException exception = assertThrows(BizException.class, () -> service.release(taskId));

        assertEquals(OpsErrorCode.RESERVATION_MISSING, exception.errorCode());
        verify(jdbc, times(2)).sql(anyString());
        assertEquals(List.of(), audit.events);
    }

    @Test
    void forfeitSettlesTheReservedAmountWithoutARefund() {
        Id ledgerId = Id.generate();
        JdbcClient.StatementSpec reservation = statement();
        JdbcClient.StatementSpec ledger = statement();
        stubStatements(reservation, ledger);
        stubLedgerEntry(reservation, Optional.of(new LedgerEntry(ledgerId, 500L, LedgerState.RESERVED)));
        when(ledger.update()).thenReturn(1);

        service.forfeit(taskId);

        verify(jdbc, times(2)).sql(anyString());
        verify(ledger).param("amountMinor", 500L);
        verify(ledger).param("state", "SETTLED");
        verify(ledger).param("ledgerId", UUID.fromString(ledgerId.value()));
        verify(ledger).update();
        AuditEvent event = singleEvent();
        assertEquals(JdbcBillingService.EVENT_FORFEITED, event.code());
        assertEquals(JdbcBillingService.SYSTEM_ACTOR, event.actorId());
        assertEquals(500L, event.details().get("amountMinor"));
        assertEquals("cancellation_forfeit", event.details().get("reason"));
        assertEquals(taskId.value(), event.details().get("taskId"));
    }

    @Test
    void forfeitIsANoOpWhenAlreadySettled() {
        JdbcClient.StatementSpec reservation = statement();
        stubStatements(reservation);
        stubLedgerEntry(reservation, Optional.of(new LedgerEntry(Id.generate(), 500L, LedgerState.SETTLED)));

        service.forfeit(taskId);

        verify(jdbc, times(1)).sql(anyString());
        assertEquals(List.of(), audit.events);
    }

    @Test
    void forfeitRejectsAReleasedReservation() {
        JdbcClient.StatementSpec reservation = statement();
        stubStatements(reservation);
        stubLedgerEntry(reservation, Optional.of(new LedgerEntry(Id.generate(), 500L, LedgerState.RELEASED)));

        BizException exception = assertThrows(BizException.class, () -> service.forfeit(taskId));

        assertEquals(OpsErrorCode.RESERVATION_MISSING, exception.errorCode());
        assertEquals(List.of(), audit.events);
    }

    @Test
    void forfeitRejectsAMissingReservation() {
        JdbcClient.StatementSpec reservation = statement();
        stubStatements(reservation);
        stubLedgerEntry(reservation, Optional.empty());

        BizException exception = assertThrows(BizException.class, () -> service.forfeit(taskId));

        assertEquals(OpsErrorCode.RESERVATION_MISSING, exception.errorCode());
        verify(jdbc, times(1)).sql(anyString());
    }

    @Test
    void forfeitRejectsANullTaskId() {
        BizException exception = assertThrows(BizException.class, () -> service.forfeit(null));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        verify(jdbc, never()).sql(anyString());
    }

    @Test
    void balanceReadsTheWalletSnapshotWithItsOwnCurrency() {
        JdbcClient.StatementSpec wallet = statement();
        stubStatements(wallet);
        stubWalletBalance(wallet, Optional.of(new WalletBalance("USD", 1234L)));

        assertEquals(Money.of("12.34", "USD"), service.balance());
        verify(wallet).param("walletId", UUID.fromString(walletId.value()));
    }

    @Test
    void balanceRejectsAnUnknownWallet() {
        JdbcClient.StatementSpec wallet = statement();
        stubStatements(wallet);
        stubWalletBalance(wallet, Optional.empty());

        BizException exception = assertThrows(BizException.class, () -> service.balance());

        assertEquals(OpsErrorCode.WALLET_NOT_FOUND, exception.errorCode());
    }

    @Test
    void mapWalletBalanceReadsTheWalletRow() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("currency")).thenReturn("CNY");
        when(resultSet.getLong("balance_minor")).thenReturn(750L);

        assertEquals(new WalletBalance("CNY", 750L), JdbcBillingService.mapWalletBalance(resultSet));
    }

    @Test
    void mapLedgerEntryReadsTheLedgerRow() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        Id ledgerId = Id.generate();
        when(resultSet.getString("ledger_id")).thenReturn(ledgerId.value());
        when(resultSet.getLong("amount_minor")).thenReturn(750L);
        when(resultSet.getString("state")).thenReturn("RESERVED");

        assertEquals(new LedgerEntry(ledgerId, 750L, LedgerState.RESERVED),
                JdbcBillingService.mapLedgerEntry(resultSet));
    }

    @Test
    void mapLedgerEntryRejectsAnUnknownState() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("ledger_id")).thenReturn(Id.generate().value());
        when(resultSet.getLong("amount_minor")).thenReturn(750L);
        when(resultSet.getString("state")).thenReturn("PENDING");

        assertThrows(BizException.class, () -> JdbcBillingService.mapLedgerEntry(resultSet));
    }

    @Test
    void toMinorUnitsConvertsScaleTwoAmounts() {
        assertEquals(1234L, JdbcBillingService.toMinorUnits(Money.of("12.34", "CNY")));
        assertEquals(5L, JdbcBillingService.toMinorUnits(Money.of("0.05", "CNY")));
        assertEquals(0L, JdbcBillingService.toMinorUnits(Money.zero("CNY")));
    }

    @Test
    void toMinorUnitsRejectsNegativeAmounts() {
        BizException exception = assertThrows(BizException.class,
                () -> JdbcBillingService.toMinorUnits(Money.of("-0.01", "CNY")));

        assertEquals(OpsErrorCode.INVALID_AMOUNT, exception.errorCode());
    }

    @Test
    void toMinorUnitsRejectsAmountsBeyondLongRange() {
        BizException exception = assertThrows(BizException.class,
                () -> JdbcBillingService.toMinorUnits(Money.of("99999999999999999999.99", "CNY")));

        assertEquals(OpsErrorCode.INVALID_AMOUNT, exception.errorCode());
    }

    @Test
    void rejectsANullAuditRepository() {
        assertThrows(BizException.class, () -> new JdbcBillingService(jdbc, null, limits, usageQuery, clock, walletId));
    }

    @Test
    void rejectsMissingCollaborators() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new JdbcBillingService(jdbc, audit, null, usageQuery, clock, walletId)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new JdbcBillingService(jdbc, audit, limits, null, clock, walletId)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new JdbcBillingService(jdbc, audit, limits, usageQuery, null, walletId)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new JdbcBillingService(jdbc, audit, limits, usageQuery, clock, walletId, null)).errorCode());
    }

    @Test
    void creditAddsToTheWalletAndRecordsTheReference() {
        JdbcClient.StatementSpec exists = statement();
        JdbcClient.StatementSpec wallet = statement();
        JdbcClient.StatementSpec topUp = statement();
        JdbcClient.StatementSpec insert = statement();
        stubStatements(exists, wallet, topUp, insert);
        stubExists(exists, false);
        stubCurrency(wallet, Optional.of("CNY"));
        when(topUp.update()).thenReturn(1);
        when(insert.update()).thenReturn(1);

        service.credit("top-up-1", Money.of("20.00", "CNY"));

        UUID walletUuid = UUID.fromString(walletId.value());
        verify(exists).param("reference", "top-up-1");
        verify(topUp).param("amount", 2000L);
        verify(topUp).param("walletId", walletUuid);
        verify(insert).param(eq("creditId"), any(UUID.class));
        verify(insert).param("walletId", walletUuid);
        verify(insert).param("amountMinor", 2000L);
        verify(insert).param("currency", "CNY");
        verify(insert).param("reference", "top-up-1");
        AuditEvent event = singleEvent();
        assertEquals(JdbcBillingService.EVENT_CREDITED, event.code());
        assertEquals(JdbcBillingService.SYSTEM_ACTOR, event.actorId());
        assertEquals(2000L, event.details().get("amountMinor"));
        assertEquals("top-up-1", event.details().get("reference"));
    }

    @Test
    void allocateRecordsTheAdministratorAndTheReason() {
        JdbcClient.StatementSpec exists = statement();
        JdbcClient.StatementSpec wallet = statement();
        JdbcClient.StatementSpec topUp = statement();
        JdbcClient.StatementSpec insert = statement();
        stubStatements(exists, wallet, topUp, insert);
        stubExists(exists, false);
        stubCurrency(wallet, Optional.of("CNY"));
        when(topUp.update()).thenReturn(1);
        when(insert.update()).thenReturn(1);

        service.allocate("alloc-1", Money.of("100.00", "CNY"), "Q4 enterprise quota", "admin-sub");

        verify(insert).param("amountMinor", 10000L);
        verify(insert).param("reference", "alloc-1");
        AuditEvent event = singleEvent();
        assertEquals(JdbcBillingService.EVENT_CREDITED, event.code());
        assertEquals("admin-sub", event.actorId());
        assertEquals(10000L, event.details().get("amountMinor"));
        assertEquals("alloc-1", event.details().get("reference"));
        assertEquals("Q4 enterprise quota", event.details().get("reason"));
        assertEquals(1, notifications.permissionNotifications.size());
        NotificationDraft draft = notifications.permissionNotifications.get(0);
        assertEquals(PermissionCodes.BILLING_ADMIN, notifications.permissionCodes.get(0));
        assertEquals(NotificationType.BILLING_ALLOCATED, draft.type());
        assertEquals("wallet", draft.refType());
        assertEquals(walletId.value(), draft.refId());
        assertTrue(draft.body().contains("100.00 CNY"));
    }

    @Test
    void allocateDoesNotNotifyAgainWhenTheReferenceWasAlreadyCredited() {
        JdbcClient.StatementSpec exists = statement();
        stubStatements(exists);
        stubExists(exists, true);

        service.allocate("alloc-1", Money.of("100.00", "CNY"), "Q4 enterprise quota", "admin-sub");

        verify(jdbc, times(1)).sql(anyString());
        assertEquals(List.of(), notifications.permissionNotifications);
        assertEquals(List.of(), notifications.permissionCodes);
    }

    @Test
    void allocateRejectsABlankReasonWithoutTouchingTheWallet() {
        BizException exception = assertThrows(BizException.class,
                () -> service.allocate("alloc-1", Money.of("100.00", "CNY"), " ", "admin-sub"));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        verify(jdbc, never()).sql(anyString());
    }

    @Test
    void allocateRejectsABlankAdministratorWithoutTouchingTheWallet() {
        BizException exception = assertThrows(BizException.class,
                () -> service.allocate("alloc-1", Money.of("100.00", "CNY"), "Q4 enterprise quota", " "));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        verify(jdbc, never()).sql(anyString());
    }

    @Test
    void releaseWithAnAdministratorRecordsTheActor() {
        Id ledgerId = Id.generate();
        JdbcClient.StatementSpec reservation = statement();
        JdbcClient.StatementSpec ledger = statement();
        JdbcClient.StatementSpec refund = statement();
        stubStatements(reservation, ledger, refund);
        stubLedgerEntry(reservation, Optional.of(new LedgerEntry(ledgerId, 500L, LedgerState.RESERVED)));
        when(ledger.update()).thenReturn(1);
        when(refund.update()).thenReturn(1);

        service.release(taskId, "admin-sub");

        AuditEvent event = singleEvent();
        assertEquals(JdbcBillingService.EVENT_RELEASED, event.code());
        assertEquals("admin-sub", event.actorId());
    }

    @Test
    void upsertLimitStoresTheLimitAndRecordsTheAdministrator() {
        List<BillingLimit> stored = service.upsertLimit(BillingPeriod.MONTHLY, new BigDecimal("100.005"),
                "admin-sub");

        assertEquals(1, stored.size());
        assertEquals(walletId, stored.get(0).walletId());
        assertEquals(BillingPeriod.MONTHLY, stored.get(0).period());
        assertEquals("100.01", stored.get(0).amount().toPlainString());
        assertEquals(NOW, stored.get(0).updatedAt());
        AuditEvent event = singleEvent();
        assertEquals(JdbcBillingService.EVENT_LIMIT_UPDATED, event.code());
        assertEquals("admin-sub", event.actorId());
        assertEquals(walletId.value(), event.details().get("walletId"));
        assertEquals("MONTHLY", event.details().get("period"));
        assertEquals(10001L, event.details().get("amountMinor"));
        assertFalse(event.details().containsKey("taskId"));
    }

    @Test
    void upsertLimitRejectsABlankAdministrator() {
        BizException exception = assertThrows(BizException.class,
                () -> service.upsertLimit(BillingPeriod.DAILY, new BigDecimal("10.00"), " "));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(List.of(), limits.limits);
        assertEquals(List.of(), audit.events);
    }

    @Test
    void creditIsIdempotentByReference() {
        JdbcClient.StatementSpec exists = statement();
        stubStatements(exists);
        stubExists(exists, true);

        service.credit("top-up-1", Money.of("20.00", "CNY"));

        verify(jdbc, times(1)).sql(anyString());
        assertEquals(List.of(), audit.events);
    }

    @Test
    void creditRejectsACurrencyMismatchWithoutRecordingTheCredit() {
        JdbcClient.StatementSpec exists = statement();
        JdbcClient.StatementSpec wallet = statement();
        stubStatements(exists, wallet);
        stubExists(exists, false);
        stubCurrency(wallet, Optional.of("USD"));

        BizException exception = assertThrows(BizException.class,
                () -> service.credit("top-up-1", Money.of("20.00", "CNY")));

        assertEquals(OpsErrorCode.INVALID_AMOUNT, exception.errorCode());
        verify(jdbc, times(2)).sql(anyString());
        assertEquals(List.of(), audit.events);
    }

    @Test
    void creditRejectsAnUnknownWallet() {
        JdbcClient.StatementSpec exists = statement();
        JdbcClient.StatementSpec wallet = statement();
        stubStatements(exists, wallet);
        stubExists(exists, false);
        stubCurrency(wallet, Optional.empty());

        BizException exception = assertThrows(BizException.class,
                () -> service.credit("top-up-1", Money.of("20.00", "CNY")));

        assertEquals(OpsErrorCode.WALLET_NOT_FOUND, exception.errorCode());
        assertEquals(List.of(), audit.events);
    }

    @Test
    void creditRejectsAZeroAmount() {
        BizException exception = assertThrows(BizException.class,
                () -> service.credit("top-up-1", Money.zero("CNY")));

        assertEquals(OpsErrorCode.INVALID_AMOUNT, exception.errorCode());
        verify(jdbc, never()).sql(anyString());
    }

    @Test
    void creditRejectsABlankReference() {
        BizException exception = assertThrows(BizException.class,
                () -> service.credit(" ", Money.of("20.00", "CNY")));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        verify(jdbc, never()).sql(anyString());
    }

    @Test
    void creditDebitsBackWhenTheCreditRowInsertFails() {
        JdbcClient.StatementSpec exists = statement();
        JdbcClient.StatementSpec wallet = statement();
        JdbcClient.StatementSpec topUp = statement();
        JdbcClient.StatementSpec insert = statement();
        JdbcClient.StatementSpec compensation = statement();
        stubStatements(exists, wallet, topUp, insert, compensation);
        stubExists(exists, false);
        stubCurrency(wallet, Optional.of("CNY"));
        when(topUp.update()).thenReturn(1);
        when(insert.update()).thenThrow(new DuplicateKeyException("duplicate reference"));
        when(compensation.update()).thenReturn(1);

        assertThrows(DuplicateKeyException.class, () -> service.credit("top-up-1", Money.of("20.00", "CNY")));

        verify(compensation).param("amount", 2000L);
        verify(compensation).param("walletId", UUID.fromString(walletId.value()));
        verify(compensation).update();
        assertEquals(List.of(), audit.events);
    }

    @Test
    void findTaskLedgerReadsTheLedgerRow() {
        JdbcClient.StatementSpec reservation = statement();
        stubStatements(reservation);
        TaskLedger ledger = new TaskLedger(taskId, Id.generate(), 500L, "CNY", LedgerState.RESERVED);
        stubTaskLedger(reservation, Optional.of(ledger));

        assertEquals(Optional.of(ledger), service.findTaskLedger(taskId));
        verify(reservation).param("taskId", UUID.fromString(taskId.value()));
    }

    @Test
    void findTaskLedgerReturnsEmptyForAnUnknownTask() {
        JdbcClient.StatementSpec reservation = statement();
        stubStatements(reservation);
        stubTaskLedger(reservation, Optional.empty());

        assertEquals(Optional.empty(), service.findTaskLedger(taskId));
    }

    @Test
    void mapTaskLedgerReadsTheRow() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        Id ledgerId = Id.generate();
        when(resultSet.getString("task_id")).thenReturn(taskId.value());
        when(resultSet.getString("ledger_id")).thenReturn(ledgerId.value());
        when(resultSet.getLong("amount_minor")).thenReturn(500L);
        when(resultSet.getString("currency")).thenReturn("CNY");
        when(resultSet.getString("state")).thenReturn("SETTLED");

        assertEquals(new TaskLedger(taskId, ledgerId, 500L, "CNY", LedgerState.SETTLED),
                JdbcBillingService.mapTaskLedger(resultSet));
    }

    @Test
    void mapTaskLedgerRejectsAnUnknownState() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("task_id")).thenReturn(taskId.value());
        when(resultSet.getString("ledger_id")).thenReturn(Id.generate().value());
        when(resultSet.getLong("amount_minor")).thenReturn(500L);
        when(resultSet.getString("currency")).thenReturn("CNY");
        when(resultSet.getString("state")).thenReturn("PENDING");

        assertThrows(BizException.class, () -> JdbcBillingService.mapTaskLedger(resultSet));
    }

    @Test
    void findTaskLedgerRejectsANullTaskId() {
        BizException exception = assertThrows(BizException.class, () -> service.findTaskLedger(null));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    private AuditEvent singleEvent() {
        assertEquals(1, audit.events.size());
        return audit.events.get(0);
    }

    private BillingLimit limit(BillingPeriod period, String amount) {
        return new BillingLimit(Id.generate(), walletId, period, new BigDecimal(amount), NOW, NOW);
    }

    private void stubStatements(JdbcClient.StatementSpec first, JdbcClient.StatementSpec... rest) {
        when(jdbc.sql(anyString())).thenReturn(first, rest);
    }

    private JdbcClient.StatementSpec statement() {
        JdbcClient.StatementSpec statement = mock(JdbcClient.StatementSpec.class);
        when(statement.param(anyString(), any())).thenReturn(statement);
        when(statement.param(anyString(), any(), anyInt())).thenReturn(statement);
        return statement;
    }

    @SuppressWarnings("unchecked")
    private void stubCurrency(JdbcClient.StatementSpec statement, Optional<String> currency) {
        JdbcClient.MappedQuerySpec<String> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(statement).query(String.class);
        when(query.optional()).thenReturn(currency);
    }

    @SuppressWarnings("unchecked")
    private void stubExists(JdbcClient.StatementSpec statement, boolean exists) {
        JdbcClient.MappedQuerySpec<Boolean> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(statement).query(Boolean.class);
        when(query.single()).thenReturn(exists);
    }

    @SuppressWarnings("unchecked")
    private void stubLedgerEntry(JdbcClient.StatementSpec statement, Optional<LedgerEntry> entry) {
        JdbcClient.MappedQuerySpec<LedgerEntry> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(statement).query(any(RowMapper.class));
        when(query.optional()).thenReturn(entry);
    }

    @SuppressWarnings("unchecked")
    private void stubWalletBalance(JdbcClient.StatementSpec statement, Optional<WalletBalance> balance) {
        JdbcClient.MappedQuerySpec<WalletBalance> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(statement).query(any(RowMapper.class));
        when(query.optional()).thenReturn(balance);
    }

    @SuppressWarnings("unchecked")
    private void stubTaskLedger(JdbcClient.StatementSpec statement, Optional<TaskLedger> ledger) {
        JdbcClient.MappedQuerySpec<TaskLedger> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(statement).query(any(RowMapper.class));
        when(query.optional()).thenReturn(ledger);
    }

    private static final class RecordingNotificationPublisher implements NotificationPublisher {

        private final List<String> permissionCodes = new ArrayList<>();
        private final List<NotificationDraft> permissionNotifications = new ArrayList<>();

        @Override
        public void notifyUser(String recipientSub, NotificationDraft draft) {
            throw new AssertionError("notifyUser must not be called");
        }

        @Override
        public void notifyPermission(String permissionCode, NotificationDraft draft) {
            permissionCodes.add(permissionCode);
            permissionNotifications.add(draft);
        }

        @Override
        public void broadcast(NotificationDraft draft) {
            throw new AssertionError("broadcast must not be called");
        }
    }

    private static final class RecordingAuditRepository implements AuditRepository {

        private final List<AuditEvent> events = new ArrayList<>();

        @Override
        public void append(AuditEvent event) {
            events.add(event);
        }

        @Override
        public List<AuditEvent> findByTimeRange(TimeRange range, int limit) {
            return List.of();
        }
    }

    private static final class RecordingBillingLimitRepository implements BillingLimitRepository {

        private final List<BillingLimit> limits = new ArrayList<>();

        void add(BillingLimit limit) {
            limits.add(limit);
        }

        @Override
        public List<BillingLimit> findByWallet(Id walletId) {
            return limits;
        }

        @Override
        public void upsert(BillingLimit limit) {
            limits.removeIf(existing -> existing.period() == limit.period());
            limits.add(limit);
        }
    }

    private static final class StubUsageQuery implements UsageQuery {

        private long spentMinor;
        private int spentCalls;
        private TimeRange window;

        @Override
        public UsageSummary summary(Id walletId, Instant fromInclusive, Instant toExclusive) {
            throw new AssertionError("summary must not be called");
        }

        @Override
        public List<DailyTaskCount> dailyTaskCounts(Instant fromInclusive, Instant toExclusive) {
            throw new AssertionError("dailyTaskCounts must not be called");
        }

        @Override
        public long spentMinor(Id walletId, Instant fromInclusive, Instant toExclusive) {
            spentCalls++;
            window = new TimeRange(fromInclusive, toExclusive);
            return spentMinor;
        }
    }
}
