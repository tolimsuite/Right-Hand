package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.id.TimeRange;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.audit.AuditEvent;
import cn.tolim.righthand.domain.audit.AuditRepository;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.billing.BillingLimit;
import cn.tolim.righthand.domain.billing.BillingLimitRepository;
import cn.tolim.righthand.domain.billing.BillingPeriod;
import cn.tolim.righthand.domain.identity.PermissionCodes;
import cn.tolim.righthand.domain.notification.NotificationDraft;
import cn.tolim.righthand.domain.notification.NotificationPublisher;
import cn.tolim.righthand.domain.notification.NotificationType;
import cn.tolim.righthand.domain.usage.UsageQuery;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

// Ported from Toonflow (MIT), apps/server/src/utils/multiTenant/billing/index.ts
public final class JdbcBillingService implements BillingGateway, TaskLedgerQuery, BillingAdministration {

    static final String EVENT_RESERVED = "BILLING_RESERVED";
    static final String EVENT_SETTLED = "BILLING_SETTLED";
    static final String EVENT_RELEASED = "BILLING_RELEASED";
    static final String EVENT_FORFEITED = "BILLING_FORFEITED";
    static final String EVENT_SETTLEMENT_HELD = "BILLING_SETTLEMENT_HELD";
    static final String EVENT_CREDITED = "BILLING_CREDITED";
    static final String EVENT_LIMIT_UPDATED = "BILLING_LIMIT_UPDATED";
    static final String SYSTEM_ACTOR = "system";

    private final JdbcClient jdbc;
    private final AuditRepository auditRepository;
    private final BillingLimitRepository limitRepository;
    private final UsageQuery usageQuery;
    private final Clock clock;
    private final Id walletId;
    private final NotificationPublisher notificationPublisher;

    public JdbcBillingService(JdbcClient jdbc, AuditRepository auditRepository, BillingLimitRepository limitRepository,
                              UsageQuery usageQuery, Clock clock, Id walletId) {
        this(jdbc, auditRepository, limitRepository, usageQuery, clock, walletId, NotificationPublisher.none());
    }

    public JdbcBillingService(JdbcClient jdbc, AuditRepository auditRepository, BillingLimitRepository limitRepository,
                              UsageQuery usageQuery, Clock clock, Id walletId,
                              NotificationPublisher notificationPublisher) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
        this.auditRepository = Validate.notNull(auditRepository, "auditRepository");
        this.limitRepository = Validate.notNull(limitRepository, "limitRepository");
        this.usageQuery = Validate.notNull(usageQuery, "usageQuery");
        this.clock = Validate.notNull(clock, "clock");
        this.walletId = Validate.notNull(walletId, "walletId");
        this.notificationPublisher = Validate.notNull(notificationPublisher, "notificationPublisher");
    }

    @Override
    public Money balance() {
        WalletBalance wallet = jdbc.sql("select currency, balance_minor from wallets where wallet_id = :walletId")
                .param("walletId", walletUuid())
                .query((resultSet, rowNumber) -> mapWalletBalance(resultSet))
                .optional()
                .orElseThrow(() -> new BizException(OpsErrorCode.WALLET_NOT_FOUND, walletId.value()));
        return Money.of(BigDecimal.valueOf(wallet.balanceMinor()).movePointLeft(2), wallet.currency());
    }

    @Override
    public Optional<TaskLedger> findTaskLedger(Id taskId) {
        Validate.notNull(taskId, "taskId");
        return jdbc.sql("""
                        select task_id, ledger_id, amount_minor, currency, state from wallet_ledger
                        where task_id = :taskId
                        """)
                .param("taskId", UUID.fromString(taskId.value()))
                .query((resultSet, rowNumber) -> mapTaskLedger(resultSet))
                .optional();
    }

    @Override
    public void reserve(Id taskId, Money estimatedCost, String requestHash) {
        Validate.notNull(taskId, "taskId");
        String hash = optionalRequestHash(requestHash);
        long amountMinor = toMinorUnits(estimatedCost);
        requireWalletCurrency(estimatedCost);
        // request_hash is the replay fence: a repeated request returns the original reservation without charging again.
        if (hash != null && ledgerExistsForRequestHash(hash)) {
            return;
        }
        // task_id uniqueness is the reservation idempotency key, the fence Toonflow builds from requestId and requestHash.
        if (reservationExists(taskId)) {
            throw new BizException(OpsErrorCode.RESERVATION_EXISTS, taskId.value());
        }
        requireWithinLimits(amountMinor);
        debitWallet(amountMinor);
        try {
            insertReservation(taskId, amountMinor, estimatedCost.currency().getCurrencyCode(), hash);
        } catch (DataAccessException exception) {
            // The debit and the ledger insert are not one transaction, so a failed insert restores the wallet.
            creditWallet(amountMinor);
            // A concurrent replay of the same request loses the unique index; it is still the same success.
            if (hash != null && ledgerExistsForRequestHash(hash)) {
                return;
            }
            throw exception;
        }
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("walletId", walletId.value());
        details.put("amountMinor", amountMinor);
        details.put("currency", estimatedCost.currency().getCurrencyCode());
        details.put("state", LedgerState.RESERVED.name());
        if (hash != null) {
            details.put("requestHash", hash);
        }
        audit(EVENT_RESERVED, taskId, SYSTEM_ACTOR, details);
    }

    @Override
    public void settle(Id taskId, Money actualCost) {
        Validate.notNull(taskId, "taskId");
        LedgerEntry entry = requireLedgerEntry(taskId);
        if (entry.state() == LedgerState.RELEASED) {
            throw new BizException(OpsErrorCode.RESERVATION_MISSING, taskId.value());
        }
        if (entry.state() == LedgerState.SETTLED) {
            // Repeat settlement is a no-op; a different amount is a conflicting state.
            if (actualCost == null) {
                return;
            }
            requireWalletCurrency(actualCost);
            if (toMinorUnits(actualCost) != entry.amountMinor()) {
                throw new BizException(OpsErrorCode.RESERVATION_EXISTS, taskId.value());
            }
            return;
        }
        if (actualCost == null) {
            // An unknown settlement amount keeps the reservation held, the same outcome as Toonflow's pendingReview charge.
            audit(EVENT_SETTLEMENT_HELD, taskId, SYSTEM_ACTOR, Map.of(
                    "walletId", walletId.value(),
                    "amountMinor", entry.amountMinor(),
                    "reason", "settlement_amount_unknown"));
            return;
        }
        requireWalletCurrency(actualCost);
        long requestedMinor = toMinorUnits(actualCost);
        // The charge never exceeds the reserved amount; Toonflow caps the settlement and records the excess.
        long chargedMinor = Math.min(requestedMinor, entry.amountMinor());
        markSettled(taskId, entry.ledgerId(), chargedMinor);
        long refundMinor = entry.amountMinor() - chargedMinor;
        if (refundMinor > 0) {
            creditWallet(refundMinor);
        }
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("walletId", walletId.value());
        details.put("amountMinor", chargedMinor);
        details.put("requestedAmountMinor", requestedMinor);
        details.put("currency", actualCost.currency().getCurrencyCode());
        details.put("capped", requestedMinor > entry.amountMinor());
        audit(EVENT_SETTLED, taskId, SYSTEM_ACTOR, details);
    }

    @Override
    public void release(Id taskId) {
        release(taskId, SYSTEM_ACTOR);
    }

    @Override
    public void release(Id taskId, String actorId) {
        Validate.notNull(taskId, "taskId");
        String actingPrincipal = Validate.notBlank(actorId, "actorId");
        LedgerEntry entry = requireLedgerEntry(taskId);
        // Repeat release is a no-op; a settled charge is no longer an open reservation.
        if (entry.state() == LedgerState.RELEASED) {
            return;
        }
        if (entry.state() == LedgerState.SETTLED) {
            throw new BizException(OpsErrorCode.RESERVATION_MISSING, taskId.value());
        }
        markReleased(taskId, entry.ledgerId());
        creditWallet(entry.amountMinor());
        audit(EVENT_RELEASED, taskId, actingPrincipal, Map.of(
                "walletId", walletId.value(),
                "amountMinor", entry.amountMinor(),
                "state", LedgerState.RELEASED.name()));
    }

    @Override
    public void forfeit(Id taskId) {
        Validate.notNull(taskId, "taskId");
        LedgerEntry entry = requireLedgerEntry(taskId);
        // A forfeit charges the reservation in full: the wallet is never credited back.
        if (entry.state() == LedgerState.SETTLED) {
            return;
        }
        if (entry.state() == LedgerState.RELEASED) {
            throw new BizException(OpsErrorCode.RESERVATION_MISSING, taskId.value());
        }
        markSettled(taskId, entry.ledgerId(), entry.amountMinor());
        audit(EVENT_FORFEITED, taskId, SYSTEM_ACTOR, Map.of(
                "walletId", walletId.value(),
                "amountMinor", entry.amountMinor(),
                "reason", "cancellation_forfeit"));
    }

    @Override
    public void credit(String reference, Money amount) {
        credit(reference, amount, null, SYSTEM_ACTOR);
    }

    @Override
    public void allocate(String reference, Money amount, String reason, String actorId) {
        String allocationReason = Validate.notBlank(reason, "reason");
        if (credit(reference, amount, allocationReason, Validate.notBlank(actorId, "actorId"))) {
            notificationPublisher.notifyPermission(PermissionCodes.BILLING_ADMIN, new NotificationDraft(
                    NotificationType.BILLING_ALLOCATED, "Billing credits allocated",
                    "Allocated " + amount.amount().toPlainString() + " " + amount.currency().getCurrencyCode()
                            + ": " + allocationReason, "wallet", walletId.value()));
        }
    }

    @Override
    public List<BillingLimit> upsertLimit(BillingPeriod period, BigDecimal amount, String actorId) {
        Validate.notNull(period, "period");
        Validate.notNull(amount, "amount");
        String actingPrincipal = Validate.notBlank(actorId, "actorId");
        Instant now = clock.instant();
        BillingLimit limit = new BillingLimit(Id.generate(), walletId, period, amount, now, now);
        limitRepository.upsert(limit);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("walletId", walletId.value());
        details.put("period", period.name());
        details.put("amountMinor", limit.amountMinor());
        audit(EVENT_LIMIT_UPDATED, null, actingPrincipal, details);
        return limitRepository.findByWallet(walletId);
    }

    private boolean credit(String reference, Money amount, String reason, String actorId) {
        String creditReference = Validate.notBlank(reference, "reference");
        long amountMinor = toMinorUnits(amount);
        if (amountMinor == 0) {
            throw new BizException(OpsErrorCode.INVALID_AMOUNT, amount.toWire());
        }
        // reference uniqueness is the credit idempotency fence, the counterpart of Toonflow's requestId fence.
        if (creditExists(creditReference)) {
            return false;
        }
        requireWalletCurrency(amount);
        creditWallet(amountMinor);
        try {
            insertCredit(creditReference, amountMinor, amount.currency().getCurrencyCode());
        } catch (DataAccessException exception) {
            // The wallet adjustment and the credit row are not one transaction, so a failed insert debits back.
            compensateCredit(amountMinor);
            throw exception;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("walletId", walletId.value());
        payload.put("amountMinor", amountMinor);
        payload.put("currency", amount.currency().getCurrencyCode());
        payload.put("reference", creditReference);
        if (reason != null) {
            payload.put("reason", reason);
        }
        auditRepository.append(new AuditEvent(Id.generate(), EVENT_CREDITED, actorId, Instant.now(), payload));
        return true;
    }

    static long toMinorUnits(Money amount) {
        Validate.notNull(amount, "amount");
        long minor;
        try {
            minor = amount.amount().movePointRight(2).longValueExact();
        } catch (ArithmeticException overflow) {
            throw new BizException(OpsErrorCode.INVALID_AMOUNT, overflow, amount.toWire());
        }
        if (minor < 0) {
            throw new BizException(OpsErrorCode.INVALID_AMOUNT, amount.toWire());
        }
        return minor;
    }

    static LedgerEntry mapLedgerEntry(ResultSet resultSet) throws SQLException {
        return new LedgerEntry(
                Id.of(resultSet.getString("ledger_id")),
                resultSet.getLong("amount_minor"),
                LedgerState.fromDatabase(resultSet.getString("state")));
    }

    static TaskLedger mapTaskLedger(ResultSet resultSet) throws SQLException {
        return new TaskLedger(
                Id.of(resultSet.getString("task_id")),
                Id.of(resultSet.getString("ledger_id")),
                resultSet.getLong("amount_minor"),
                resultSet.getString("currency"),
                LedgerState.fromDatabase(resultSet.getString("state")));
    }

    static WalletBalance mapWalletBalance(ResultSet resultSet) throws SQLException {
        return new WalletBalance(resultSet.getString("currency"), resultSet.getLong("balance_minor"));
    }

    private void insertReservation(Id taskId, long amountMinor, String currency, String requestHash) {
        jdbc.sql("""
                        insert into wallet_ledger (ledger_id, wallet_id, task_id, amount_minor, currency, state,
                                                   request_hash, created_at, updated_at)
                        values (:ledgerId, :walletId, :taskId, :amountMinor, :currency, :state, :requestHash,
                                now(), now())
                        """)
                .param("ledgerId", UUID.randomUUID())
                .param("walletId", walletUuid())
                .param("taskId", UUID.fromString(taskId.value()))
                .param("amountMinor", amountMinor)
                .param("currency", currency)
                .param("state", LedgerState.RESERVED.name())
                .param("requestHash", requestHash, Types.VARCHAR)
                .update();
    }

    private void insertCredit(String reference, long amountMinor, String currency) {
        jdbc.sql("""
                        insert into wallet_credits (credit_id, wallet_id, amount_minor, currency, reference, created_at)
                        values (:creditId, :walletId, :amountMinor, :currency, :reference, now())
                        """)
                .param("creditId", UUID.randomUUID())
                .param("walletId", walletUuid())
                .param("amountMinor", amountMinor)
                .param("currency", currency)
                .param("reference", reference)
                .update();
    }

    private boolean creditExists(String reference) {
        return jdbc.sql("select exists(select 1 from wallet_credits where reference = :reference)")
                .param("reference", reference)
                .query(Boolean.class)
                .single();
    }

    private void markSettled(Id taskId, Id ledgerId, long amountMinor) {
        int updated = jdbc.sql("""
                        update wallet_ledger set amount_minor = :amountMinor, state = :state, updated_at = now()
                        where ledger_id = :ledgerId and state = 'RESERVED'
                        """)
                .param("amountMinor", amountMinor)
                .param("state", LedgerState.SETTLED.name())
                .param("ledgerId", UUID.fromString(ledgerId.value()))
                .update();
        if (updated == 0) {
            throw new BizException(OpsErrorCode.RESERVATION_MISSING, taskId.value());
        }
    }

    private void markReleased(Id taskId, Id ledgerId) {
        int updated = jdbc.sql("""
                        update wallet_ledger set state = :state, updated_at = now()
                        where ledger_id = :ledgerId and state = 'RESERVED'
                        """)
                .param("state", LedgerState.RELEASED.name())
                .param("ledgerId", UUID.fromString(ledgerId.value()))
                .update();
        if (updated == 0) {
            throw new BizException(OpsErrorCode.RESERVATION_MISSING, taskId.value());
        }
    }

    private void audit(String code, Id taskId, String actorId, Map<String, Object> details) {
        Map<String, Object> payload = new LinkedHashMap<>(details);
        if (taskId != null) {
            payload.put("taskId", taskId.value());
        }
        auditRepository.append(new AuditEvent(Id.generate(), code, actorId, Instant.now(), payload));
    }

    private void requireWithinLimits(long scheduledMinor) {
        List<BillingLimit> limits = limitRepository.findByWallet(walletId);
        if (limits.isEmpty()) {
            return;
        }
        Instant now = clock.instant();
        for (BillingLimit limit : limits) {
            TimeRange window = limit.period().window(now);
            long spentMinor = usageQuery.spentMinor(walletId, window.startInclusive(), window.endExclusive());
            if (limit.wouldExceed(spentMinor, scheduledMinor)) {
                throw new BizException(OpsErrorCode.QUOTA_EXCEEDED, limit.period().name(),
                        limit.amount().toPlainString());
            }
        }
    }

    private void requireWalletCurrency(Money amount) {
        String stored = jdbc.sql("select currency from wallets where wallet_id = :walletId")
                .param("walletId", walletUuid())
                .query(String.class)
                .optional()
                .orElseThrow(() -> new BizException(OpsErrorCode.WALLET_NOT_FOUND, walletId.value()));
        if (!stored.equals(amount.currency().getCurrencyCode())) {
            throw new BizException(OpsErrorCode.INVALID_AMOUNT, amount.toWire());
        }
    }

    private boolean reservationExists(Id taskId) {
        return jdbc.sql("select exists(select 1 from wallet_ledger where task_id = :taskId)")
                .param("taskId", UUID.fromString(taskId.value()))
                .query(Boolean.class)
                .single();
    }

    private boolean ledgerExistsForRequestHash(String requestHash) {
        return jdbc.sql("select exists(select 1 from wallet_ledger where request_hash = :requestHash)")
                .param("requestHash", requestHash)
                .query(Boolean.class)
                .single();
    }

    private static String optionalRequestHash(String requestHash) {
        return requestHash == null ? null : Validate.notBlank(requestHash, "requestHash");
    }

    private LedgerEntry requireLedgerEntry(Id taskId) {
        return jdbc.sql("""
                        select ledger_id, amount_minor, state from wallet_ledger
                        where task_id = :taskId
                        """)
                .param("taskId", UUID.fromString(taskId.value()))
                .query((resultSet, rowNumber) -> mapLedgerEntry(resultSet))
                .optional()
                .orElseThrow(() -> new BizException(OpsErrorCode.RESERVATION_MISSING, taskId.value()));
    }

    private void creditWallet(long amountMinor) {
        jdbc.sql("""
                        update wallets set balance_minor = balance_minor + :amount, updated_at = now()
                        where wallet_id = :walletId
                        """)
                .param("amount", amountMinor)
                .param("walletId", walletUuid())
                .update();
    }

    private void compensateCredit(long amountMinor) {
        jdbc.sql("""
                        update wallets set balance_minor = balance_minor - :amount, updated_at = now()
                        where wallet_id = :walletId
                        """)
                .param("amount", amountMinor)
                .param("walletId", walletUuid())
                .update();
    }

    private void debitWallet(long amountMinor) {
        int debited = jdbc.sql("""
                        update wallets set balance_minor = balance_minor - :amount, updated_at = now()
                        where wallet_id = :walletId and balance_minor >= :amount
                        """)
                .param("amount", amountMinor)
                .param("walletId", walletUuid())
                .update();
        if (debited == 0) {
            throw new BizException(OpsErrorCode.INSUFFICIENT_FUNDS, walletId.value());
        }
    }

    private UUID walletUuid() {
        return UUID.fromString(walletId.value());
    }
}
