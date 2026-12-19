package cn.tolim.righthand.application.core.billing.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.billing.enums.BillingConstants;
import cn.tolim.righthand.application.core.billing.error.BillingBalanceErrors;
import cn.tolim.righthand.application.core.billing.service.IAccountUpdateService;
import cn.tolim.righthand.application.core.notify.config.WechatNotifyConfig;
import cn.tolim.righthand.application.core.notify.service.IWechatNotifyConfigService;
import cn.tolim.righthand.application.core.notify.service.IWechatNotifyService;
import cn.tolim.righthand.application.core.platform.domain.RightHandBalanceLog;
import cn.tolim.righthand.application.core.platform.domain.RightHandUserProfile;
import cn.tolim.righthand.application.core.platform.mapper.RightHandUserProfileMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandBalanceLogService;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserProfileService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.annotation.PreDestroy;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
public class AccountUpdateServiceImpl implements IAccountUpdateService {
    @Autowired
    private IRightHandUserProfileService rightHandUserProfileService;

    @Autowired
    private IRightHandBalanceLogService rightHandBalanceLogService;

    @Autowired
    private RightHandUserProfileMapper rightHandUserProfileMapper;

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private IWechatNotifyConfigService wechatNotifyConfigService;

    @Autowired
    private IWechatNotifyService wechatNotifyService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private static final String ACCOUNT_LOCK_PREFIX = "account:update:lock:";
    private static final long LOCK_WAIT_SECONDS = 10;
    private static final long LOCK_TTL_SECONDS = 30;
    private static final long LOCK_RENEW_INTERVAL_MS = (LOCK_TTL_SECONDS * 1000L) / 3L;
    private static final long LOCK_MAX_HOLD_SECONDS = 180;

    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private static final DefaultRedisScript<Long> RENEW_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('pexpire', KEYS[1], ARGV[2]) else return 0 end",
            Long.class);

    private static final int LOCK_RENEW_POOL_SIZE = 4;
    private static final int MAX_LEDGER_BATCH_TRACES = 200;
    private static final int MAX_LEDGER_TYPES_PER_TRACE = 5;
    private static final int MAX_LEDGER_BATCH_ROWS = MAX_LEDGER_BATCH_TRACES * MAX_LEDGER_TYPES_PER_TRACE;

    private final ScheduledExecutorService lockRenewExecutor =
            Executors.newScheduledThreadPool(LOCK_RENEW_POOL_SIZE, new ThreadFactory() {
                private final AtomicLong counter = new AtomicLong(0);

                @Override
                public Thread newThread(Runnable r) {
                    Thread t = new Thread(r, "account-lock-watchdog-" + counter.incrementAndGet());
                    t.setDaemon(true);
                    return t;
                }
            });

    @PreDestroy
    public void shutdownLockRenewExecutor() {
        lockRenewExecutor.shutdownNow();
    }

    @Override
    public void freeze(Long userId, BigDecimal amount, String traceId, String bizType, String bizName) {
        freeze(userId, amount, traceId, bizType, bizName, null);
    }

    @Override
    public void freeze(
            Long userId, BigDecimal amount, String traceId, String bizType, String bizName, String modelCode) {
        BigDecimal normalizedAmount = BillingConstants.normalizeAccountAmount(amount);
        AtomicBoolean notifyLowBalance = new AtomicBoolean(false);
        executeWithUserLock(userId, () -> {
            newTx().executeWithoutResult(s -> {
                if (balanceLogExists(traceId, "freeze")) {
                    log.info("冻结已执行，跳过, traceId={}", traceId);
                    return;
                }

                RightHandUserProfile profile = getProfileInternal(userId);
                BigDecimal balance = profile.getBalance() == null ? BigDecimal.ZERO : profile.getBalance();

                if (balance.compareTo(normalizedAmount) < 0) {
                    log.info("冻结余额不足, userId={}, balance={}, amount={}", userId, balance, normalizedAmount);
                    throw BillingBalanceErrors.preholdNotEnough();
                }

                int affected =
                        casBalanceFrozen(userId, normalizedAmount.negate(), normalizedAmount, normalizedAmount, null);
                if (affected == 0) {
                    log.warn("冻结条件更新未命中, userId={}, amount={}", userId, normalizedAmount);
                    throw new ServiceException("系统繁忙");
                }
                BigDecimal afterBalance = balance.subtract(normalizedAmount);
                notifyLowBalance.set(isBelowBalanceReminderThreshold(afterBalance));
                saveBalanceLog(
                        userId,
                        "freeze",
                        normalizedAmount.negate(),
                        balance,
                        afterBalance,
                        traceId,
                        bizType,
                        bizName,
                        modelCode);
            });
        });
        notifyLowBalanceIfNeeded(notifyLowBalance.get(), userId, bizType, bizName, normalizedAmount);
    }

    @Override
    public boolean hasFreezeRecord(String traceId) {
        return StrUtil.isNotBlank(traceId) && balanceLogExists(traceId, "freeze");
    }

    @Override
    public boolean hasRefundRecord(String traceId) {
        return StrUtil.isNotBlank(traceId) && balanceLogExists(traceId, "unfreeze");
    }

    @Override
    public boolean hasConsumeRecord(String traceId) {
        return StrUtil.isNotBlank(traceId) && balanceLogExists(traceId, "consume");
    }

    @Override
    public WalletLedgerEvidence inspectLedger(String traceId) {
        if (StrUtil.isBlank(traceId)) {
            return invalidLedgerEvidence(traceId);
        }
        List<RightHandBalanceLog> logs = rightHandBalanceLogService.list(Wrappers.<RightHandBalanceLog>lambdaQuery()
                .eq(RightHandBalanceLog::getRelatedId, traceId)
                .select(
                        RightHandBalanceLog::getUserId,
                        RightHandBalanceLog::getChangeType,
                        RightHandBalanceLog::getAmount,
                        RightHandBalanceLog::getRelatedId,
                        RightHandBalanceLog::getDelFlag));
        return inspectLedgerRows(traceId, logs);
    }

    @Override
    public Map<String, WalletLedgerEvidence> inspectLedgerBatch(Collection<String> traceIds) {
        if (traceIds == null
                || traceIds.size() > MAX_LEDGER_BATCH_TRACES
                || traceIds.stream().anyMatch(StrUtil::isBlank)) throw new IllegalArgumentException("批量账本范围无效");
        if (traceIds.isEmpty()) return Map.of();
        LinkedHashSet<String> unique = new LinkedHashSet<>(traceIds);
        List<RightHandBalanceLog> logs = rightHandBalanceLogService.list(Wrappers.<RightHandBalanceLog>lambdaQuery()
                .in(RightHandBalanceLog::getRelatedId, unique)
                .select(
                        RightHandBalanceLog::getUserId,
                        RightHandBalanceLog::getChangeType,
                        RightHandBalanceLog::getAmount,
                        RightHandBalanceLog::getRelatedId,
                        RightHandBalanceLog::getDelFlag)
                .last("LIMIT " + (MAX_LEDGER_BATCH_ROWS + 1)));
        if (logs == null || logs.size() > MAX_LEDGER_BATCH_ROWS) throw new IllegalStateException("批量账本读取不完整");
        Map<String, List<RightHandBalanceLog>> grouped = new LinkedHashMap<>();
        for (String traceId : unique) grouped.put(traceId, new ArrayList<>());
        for (RightHandBalanceLog row : logs) {
            if (row == null || !unique.contains(row.getRelatedId())) throw new IllegalStateException("批量账本范围不一致");
            grouped.get(row.getRelatedId()).add(row);
        }
        Map<String, WalletLedgerEvidence> result = new LinkedHashMap<>();
        for (Map.Entry<String, List<RightHandBalanceLog>> entry : grouped.entrySet())
            result.put(entry.getKey(), inspectLedgerRows(entry.getKey(), entry.getValue()));
        return Collections.unmodifiableMap(result);
    }

    private WalletLedgerEvidence inspectLedgerRows(String traceId, List<RightHandBalanceLog> logs) {
        if (CollectionUtil.isEmpty(logs)) {
            return emptyLedgerEvidence(traceId);
        }

        Long userId = null;
        BigDecimal frozen = BigDecimal.ZERO;
        BigDecimal consumed = BigDecimal.ZERO;
        BigDecimal settleRefunded = BigDecimal.ZERO;
        BigDecimal unfrozen = BigDecimal.ZERO;
        BigDecimal settleUnfrozen = BigDecimal.ZERO;
        java.util.Map<String, Integer> counts = new java.util.HashMap<>();
        for (RightHandBalanceLog entry : logs) {
            if (entry == null
                    || entry.getUserId() == null
                    || entry.getAmount() == null
                    || entry.getAmount().signum() == 0
                    || !Objects.equals(traceId, entry.getRelatedId())
                    || !"0".equals(entry.getDelFlag())) {
                return invalidLedgerEvidence(traceId);
            }
            if (userId == null) {
                userId = entry.getUserId();
            } else if (!Objects.equals(userId, entry.getUserId())) {
                return invalidLedgerEvidence(traceId);
            }
            String type = entry.getChangeType();
            if (StrUtil.isBlank(type)) {
                return invalidLedgerEvidence(traceId);
            }
            int count = counts.merge(type, 1, Integer::sum);
            if (count != 1) {
                return invalidLedgerEvidence(traceId);
            }
            BigDecimal amount = BillingConstants.normalizeAccountAmount(entry.getAmount());
            switch (type) {
                case "freeze" -> {
                    if (amount.signum() >= 0) return invalidLedgerEvidence(traceId);
                    frozen = amount.abs();
                }
                case "consume" -> {
                    if (amount.signum() >= 0) return invalidLedgerEvidence(traceId);
                    consumed = amount.abs();
                }
                case "settle_refund" -> {
                    if (amount.signum() <= 0) return invalidLedgerEvidence(traceId);
                    settleRefunded = amount;
                }
                case "unfreeze" -> {
                    if (amount.signum() <= 0) return invalidLedgerEvidence(traceId);
                    unfrozen = amount;
                }
                case "settle_unfreeze" -> {
                    if (amount.signum() <= 0) return invalidLedgerEvidence(traceId);
                    settleUnfrozen = amount;
                }
                default -> {
                    return invalidLedgerEvidence(traceId);
                }
            }
        }
        if (!Integer.valueOf(1).equals(counts.get("freeze"))) {
            return invalidLedgerEvidence(traceId);
        }
        BigDecimal netConsumed = consumed.subtract(settleRefunded);
        if (netConsumed.signum() < 0) {
            return invalidLedgerEvidence(traceId);
        }
        return new WalletLedgerEvidence(
                traceId,
                WalletLedgerEvidenceState.VALID,
                userId,
                BillingConstants.normalizeAccountAmount(frozen),
                BillingConstants.normalizeAccountAmount(consumed),
                BillingConstants.normalizeAccountAmount(settleRefunded),
                BillingConstants.normalizeAccountAmount(unfrozen),
                BillingConstants.normalizeAccountAmount(settleUnfrozen),
                BillingConstants.normalizeAccountAmount(netConsumed));
    }

    private WalletLedgerEvidence invalidLedgerEvidence(String traceId) {
        BigDecimal zero = BillingConstants.normalizeAccountAmount(BigDecimal.ZERO);
        return new WalletLedgerEvidence(
                traceId, WalletLedgerEvidenceState.INVALID, null, zero, zero, zero, zero, zero, zero);
    }

    private WalletLedgerEvidence emptyLedgerEvidence(String traceId) {
        BigDecimal zero = BillingConstants.normalizeAccountAmount(BigDecimal.ZERO);
        return new WalletLedgerEvidence(
                traceId, WalletLedgerEvidenceState.EMPTY, null, zero, zero, zero, zero, zero, zero);
    }

    @Override
    public BigDecimal resolveFrozenAmount(String traceId, BigDecimal fallbackAmount) {
        List<RightHandBalanceLog> logs = rightHandBalanceLogService.list(Wrappers.<RightHandBalanceLog>lambdaQuery()
                .eq(RightHandBalanceLog::getRelatedId, traceId)
                .eq(RightHandBalanceLog::getChangeType, "freeze")
                .select(RightHandBalanceLog::getAmount));
        if (CollectionUtil.isEmpty(logs)) {
            return BillingConstants.normalizeAccountAmount(fallbackAmount);
        }
        BigDecimal frozenAmount = logs.stream()
                .map(log -> Objects.isNull(log.getAmount())
                        ? BigDecimal.ZERO
                        : log.getAmount().abs())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return BillingConstants.normalizeAccountAmount(frozenAmount);
    }

    @Override
    public void settle(Long userId, BigDecimal amount, String traceId, String bizType, String bizName) {
        BigDecimal normalizedAmount = BillingConstants.normalizeAccountAmount(amount);
        executeWithUserLock(userId, () -> {
            newTx().executeWithoutResult(s -> {
                if (balanceLogExists(traceId, "consume")) {
                    log.info("结算已执行，跳过, traceId={}", traceId);
                    return;
                }

                RightHandUserProfile profile = getProfileInternal(userId);
                BigDecimal balance = profile.getBalance() == null ? BigDecimal.ZERO : profile.getBalance();

                int affected =
                        casBalanceFrozen(userId, null, normalizedAmount.negate(), normalizedAmount, normalizedAmount);
                if (affected == 0) {
                    log.warn("结算并发冲突或冻结不足, userId={}, amount={}", userId, normalizedAmount);
                    throw new ServiceException("系统繁忙");
                }
                saveBalanceLog(
                        userId, "consume", normalizedAmount.negate(), balance, balance, traceId, bizType, bizName);
            });
        });
    }

    @Override
    public BigDecimal resolveConsumedAmount(String traceId, BigDecimal fallbackAmount) {
        List<RightHandBalanceLog> logs = rightHandBalanceLogService.list(Wrappers.<RightHandBalanceLog>lambdaQuery()
                .eq(RightHandBalanceLog::getRelatedId, traceId)
                .eq(RightHandBalanceLog::getChangeType, "consume")
                .select(RightHandBalanceLog::getAmount));
        if (CollectionUtil.isEmpty(logs)) {
            return BillingConstants.normalizeAccountAmount(fallbackAmount);
        }
        BigDecimal consumedAmount = logs.stream()
                .map(log -> Objects.isNull(log.getAmount())
                        ? BigDecimal.ZERO
                        : log.getAmount().abs())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return BillingConstants.normalizeAccountAmount(consumedAmount);
    }

    @Override
    public void refund(Long userId, BigDecimal amount, String traceId, String bizType, String bizName) {
        BigDecimal normalizedAmount = BillingConstants.normalizeAccountAmount(amount);
        executeWithUserLock(userId, () -> {
            newTx().executeWithoutResult(s -> {
                if (balanceLogExists(traceId, "unfreeze")) {
                    WalletLedgerEvidence prior = inspectLedger(traceId);
                    if (prior == null
                            || !prior.valid()
                            || !java.util.Objects.equals(userId, prior.userId())
                            || prior.unfrozenAmount().compareTo(normalizedAmount) != 0) {
                        throw new ServiceException("原退回流水金额或归属不一致");
                    }
                    log.info("退回已执行，跳过, traceId={}", traceId);
                    return;
                }

                WalletLedgerEvidence ledger = inspectLedger(traceId);
                if (normalizedAmount.signum() > 0
                        && (ledger == null
                                || !ledger.valid()
                                || !java.util.Objects.equals(userId, ledger.userId())
                                || ledger.frozenAmount()
                                                .subtract(ledger.grossConsumedAmount())
                                                .subtract(ledger.unfrozenAmount())
                                                .subtract(ledger.settleUnfrozenAmount())
                                                .compareTo(normalizedAmount)
                                        < 0)) {
                    throw new ServiceException("原冻结流水已结算或不一致，不能重复解冻");
                }

                RightHandUserProfile profile = getProfileInternal(userId);
                BigDecimal balance = profile.getBalance() == null ? BigDecimal.ZERO : profile.getBalance();

                int affected =
                        casBalanceFrozen(userId, normalizedAmount, normalizedAmount.negate(), normalizedAmount, null);
                if (affected == 0) {
                    log.warn("退回并发冲突或冻结不足, userId={}, amount={}", userId, normalizedAmount);
                    throw new ServiceException("系统繁忙");
                }
                BigDecimal afterBalance = balance.add(normalizedAmount);
                saveBalanceLog(userId, "unfreeze", normalizedAmount, balance, afterBalance, traceId, bizType, bizName);
            });
        });
    }

    @Override
    public void settleRefundFromFrozen(Long userId, BigDecimal amount, String traceId, String bizType, String bizName) {
        BigDecimal normalizedAmount = BillingConstants.normalizeAccountAmount(amount);
        executeWithUserLock(userId, () -> {
            newTx().executeWithoutResult(s -> {
                if (balanceLogExists(traceId, "settle_unfreeze")) {
                    log.info("结算差额退回（冻结）已执行，跳过, traceId={}", traceId);
                    return;
                }

                RightHandUserProfile profile = getProfileInternal(userId);
                BigDecimal balance = profile.getBalance() == null ? BigDecimal.ZERO : profile.getBalance();

                int affected =
                        casBalanceFrozen(userId, normalizedAmount, normalizedAmount.negate(), normalizedAmount, null);
                if (affected == 0) {
                    log.warn(
                            "结算差额退回（冻结）并发冲突或冻结不足, userId={}, amount={}, traceId={}", userId, normalizedAmount, traceId);
                    throw new ServiceException("系统繁忙");
                }
                BigDecimal afterBalance = balance.add(normalizedAmount);
                saveBalanceLog(
                        userId, "settle_unfreeze", normalizedAmount, balance, afterBalance, traceId, bizType, bizName);
            });
        });
    }

    @Override
    public void settleRefund(Long userId, BigDecimal amount, String traceId, String bizType, String bizName) {
        BigDecimal normalizedAmount = BillingConstants.normalizeAccountAmount(amount);
        executeWithUserLock(userId, () -> {
            newTx().executeWithoutResult(s -> {
                if (balanceLogExists(traceId, "settle_refund")) {
                    log.info("结算差额退回已执行，跳过, traceId={}", traceId);
                    return;
                }

                RightHandUserProfile profile = getProfileInternal(userId);
                BigDecimal balance = profile.getBalance() == null ? BigDecimal.ZERO : profile.getBalance();

                int affected = casBalanceFrozen(userId, normalizedAmount, null, null, normalizedAmount.negate());
                if (affected == 0) {
                    log.warn("settleRefund 并发冲突或消费累计不足, userId={}, amount={}", userId, normalizedAmount);
                    throw new ServiceException("系统繁忙");
                }
                BigDecimal afterBalance = balance.add(normalizedAmount);
                saveBalanceLog(
                        userId, "settle_refund", normalizedAmount, balance, afterBalance, traceId, bizType, bizName);
            });
        });
    }

    @Override
    public void directConsume(Long userId, BigDecimal amount, String traceId, String bizType, String bizName) {
        BigDecimal normalizedAmount = BillingConstants.normalizeAccountAmount(amount);
        AtomicBoolean notifyLowBalance = new AtomicBoolean(false);
        executeWithUserLock(userId, () -> {
            newTx().executeWithoutResult(s -> {
                if (balanceLogExists(traceId, "consume")) {
                    log.info("直接消费已执行，跳过, traceId={}", traceId);
                    return;
                }

                RightHandUserProfile profile = getProfileInternal(userId);
                BigDecimal balance = profile.getBalance() == null ? BigDecimal.ZERO : profile.getBalance();

                if (balance.compareTo(normalizedAmount) < 0) {
                    log.info("直接消费余额不足, userId={}, balance={}, amount={}", userId, balance, normalizedAmount);
                    throw BillingBalanceErrors.balanceNotEnough();
                }

                int affected =
                        casBalanceFrozen(userId, normalizedAmount.negate(), null, normalizedAmount, normalizedAmount);
                if (affected == 0) {
                    log.warn("直接消费并发冲突, userId={}, amount={}", userId, normalizedAmount);
                    throw new ServiceException("系统繁忙");
                }
                BigDecimal afterBalance = balance.subtract(normalizedAmount);
                notifyLowBalance.set(isBelowBalanceReminderThreshold(afterBalance));
                saveBalanceLog(
                        userId, "consume", normalizedAmount.negate(), balance, afterBalance, traceId, bizType, bizName);
            });
        });
        notifyLowBalanceIfNeeded(notifyLowBalance.get(), userId, bizType, bizName, normalizedAmount);
    }

    @Override
    public BigDecimal settleExtraCharge(Long userId, BigDecimal extra, String traceId, String bizType, String bizName) {
        BigDecimal normalizedExtra = BillingConstants.normalizeAccountAmount(extra);
        java.util.concurrent.atomic.AtomicReference<BigDecimal> totalCharged =
                new java.util.concurrent.atomic.AtomicReference<>(BigDecimal.ZERO);
        AtomicBoolean notifyLowBalance = new AtomicBoolean(false);
        executeWithUserLock(userId, () -> {
            newTx().executeWithoutResult(s -> {
                BigDecimal alreadyCharged = sumExtraCharged(traceId);
                BigDecimal remaining = normalizedExtra.subtract(alreadyCharged);
                if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
                    log.info(
                            "补扣已全额完成，跳过, traceId={}, extra={}, alreadyCharged={}",
                            traceId,
                            normalizedExtra,
                            alreadyCharged);
                    totalCharged.set(alreadyCharged);
                    return;
                }

                RightHandUserProfile profile = getProfileInternal(userId);
                BigDecimal balance = profile.getBalance() == null ? BigDecimal.ZERO : profile.getBalance();

                BigDecimal actualExtra = remaining.min(balance.max(BigDecimal.ZERO));
                if (actualExtra.compareTo(BigDecimal.ZERO) <= 0) {
                    log.info(
                            "补扣跳过(余额为0), userId={}, remaining={}, balance={}, alreadyCharged={}",
                            userId,
                            remaining,
                            balance,
                            alreadyCharged);
                    totalCharged.set(alreadyCharged);
                    return;
                }

                int affected = casBalanceFrozen(userId, actualExtra.negate(), null, actualExtra, actualExtra);
                if (affected == 0) {
                    log.warn("补扣并发冲突, userId={}, actualExtra={}", userId, actualExtra);
                    totalCharged.set(alreadyCharged);
                    return;
                }
                BigDecimal afterBalance = balance.subtract(actualExtra);
                notifyLowBalance.set(isBelowBalanceReminderThreshold(afterBalance));
                saveBalanceLog(
                        userId, "settle_extra", actualExtra.negate(), balance, afterBalance, traceId, bizType, bizName);
                totalCharged.set(alreadyCharged.add(actualExtra));
                log.info(
                        "补扣成功, traceId={}, 本次补扣={}, 累计补扣={}, 总需补扣={}",
                        traceId,
                        actualExtra,
                        totalCharged.get(),
                        normalizedExtra);
            });
        });
        notifyLowBalanceIfNeeded(notifyLowBalance.get(), userId, bizType, bizName, normalizedExtra);
        return BillingConstants.normalizeAccountAmount(totalCharged.get());
    }

    private BigDecimal sumExtraCharged(String traceId) {
        List<RightHandBalanceLog> logs = rightHandBalanceLogService.list(Wrappers.<RightHandBalanceLog>lambdaQuery()
                .eq(RightHandBalanceLog::getRelatedId, traceId)
                .eq(RightHandBalanceLog::getChangeType, "settle_extra")
                .select(RightHandBalanceLog::getAmount));
        if (logs == null || logs.isEmpty()) {
            return BigDecimal.ZERO;
        }
        return logs.stream()
                .map(l ->
                        l.getAmount() == null ? BigDecimal.ZERO : l.getAmount().abs())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Override
    public void adminAdjust(Long userId, BigDecimal delta, String traceId, String bizName) {
        BigDecimal normalizedDelta = BillingConstants.normalizeAccountAmount(delta);
        if (normalizedDelta == null || normalizedDelta.signum() == 0) {
            log.info("管理员调整金额为空或为零, userId={}", userId);
            throw new ServiceException("金额有误");
        }
        executeWithUserLock(userId, () -> {
            newTx().executeWithoutResult(s -> {
                if (balanceLogExists(traceId, "admin_adjust")) {
                    log.info("管理员调整已执行，跳过, traceId={}", traceId);
                    return;
                }

                RightHandUserProfile profile = getProfileInternal(userId);
                BigDecimal balance = profile.getBalance() == null ? BigDecimal.ZERO : profile.getBalance();

                if (normalizedDelta.signum() < 0 && balance.compareTo(normalizedDelta.abs()) < 0) {
                    log.info("管理员扣减余额不足, userId={}, balance={}, delta={}", userId, balance, normalizedDelta);
                    throw BillingBalanceErrors.balanceNotEnough();
                }

                int affected = casBalanceFrozen(userId, normalizedDelta, null, null, null);
                if (affected == 0) {
                    log.warn("管理员调整并发冲突或余额不足, userId={}, delta={}", userId, normalizedDelta);
                    throw new ServiceException("系统繁忙");
                }
                BigDecimal afterBalance = balance.add(normalizedDelta);
                saveBalanceLog(
                        userId,
                        "admin_adjust",
                        normalizedDelta,
                        balance,
                        afterBalance,
                        traceId,
                        "admin_adjust",
                        bizName);
            });
        });
    }

    @Override
    public void reward(Long userId, BigDecimal amount, String traceId, String bizType, String bizName) {
        BigDecimal normalizedAmount = BillingConstants.normalizeAccountAmount(amount);
        if (normalizedAmount == null || normalizedAmount.signum() <= 0) {
            log.info("奖励金额为空或非正数, userId={}, amount={}, traceId={}", userId, normalizedAmount, traceId);
            throw new ServiceException("金额有误");
        }
        executeWithUserLock(userId, () -> {
            newTx().executeWithoutResult(s -> {
                if (balanceLogExists(traceId, "reward")) {
                    log.info("奖励已发放，跳过, traceId={}", traceId);
                    return;
                }

                RightHandUserProfile profile = getProfileInternal(userId);
                BigDecimal balance = profile.getBalance() == null ? BigDecimal.ZERO : profile.getBalance();

                int affected = casBalanceFrozen(userId, normalizedAmount, null, null, null);
                if (affected == 0) {
                    log.warn("奖励入账并发冲突, userId={}, amount={}, traceId={}", userId, normalizedAmount, traceId);
                    throw new ServiceException("系统繁忙");
                }
                BigDecimal afterBalance = balance.add(normalizedAmount);
                saveBalanceLog(userId, "reward", normalizedAmount, balance, afterBalance, traceId, bizType, bizName);
            });
        });
    }

    @Override
    public RightHandUserProfile getProfile(Long userId) {
        return getProfileInternal(userId);
    }

    @Override
    public void precheckBalance(Long userId, BigDecimal amount) {
        BigDecimal normalizedAmount = BillingConstants.normalizeAccountAmount(amount);
        if (Objects.isNull(userId)
                || Objects.isNull(normalizedAmount)
                || normalizedAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        RightHandUserProfile profile = getProfileInternal(userId);
        BigDecimal balance = profile.getBalance() == null ? BigDecimal.ZERO : profile.getBalance();
        if (balance.compareTo(normalizedAmount) < 0) {
            log.info("余额前置预检不足, userId={}, balance={}, required={}", userId, balance, normalizedAmount);
            throw BillingBalanceErrors.preholdNotEnough();
        }
    }

    private boolean balanceLogExists(String traceId, String changeType) {
        return rightHandBalanceLogService.count(Wrappers.<RightHandBalanceLog>lambdaQuery()
                        .eq(RightHandBalanceLog::getRelatedId, traceId)
                        .eq(RightHandBalanceLog::getChangeType, changeType)
                        .last("LIMIT 1"))
                > 0;
    }

    private TransactionTemplate newTx() {
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return txTemplate;
    }

    @SuppressWarnings("unchecked")
    private void executeWithUserLock(Long userId, Runnable action) {
        String lockKey = ACCOUNT_LOCK_PREFIX + userId;
        String token = UUID.randomUUID().toString();
        for (int i = 0; i < LOCK_WAIT_SECONDS; i++) {
            Boolean locked = redisCache
                    .redisTemplate
                    .opsForValue()
                    .setIfAbsent(lockKey, token, LOCK_TTL_SECONDS, TimeUnit.SECONDS);
            if (locked != null && locked) {
                long startMs = System.currentTimeMillis();
                ScheduledFuture<?> watchdog = lockRenewExecutor.scheduleAtFixedRate(
                        () -> {
                            try {
                                long heldSeconds = (System.currentTimeMillis() - startMs) / 1000L;
                                if (heldSeconds >= LOCK_MAX_HOLD_SECONDS) {
                                    log.error("账户锁持有超过最大时长，停止续约, userId={}, heldSeconds={}", userId, heldSeconds);
                                    throw new RuntimeException("lock-hold-exceeded");
                                }
                                Long renewed = (Long) redisCache.redisTemplate.execute(
                                        RENEW_SCRIPT,
                                        Collections.singletonList(lockKey),
                                        token,
                                        String.valueOf(LOCK_TTL_SECONDS * 1000L));
                                if (renewed == null || renewed == 0L) {
                                    log.warn("账户锁续约失败（锁可能已被其他持有者抢占或过期）, userId={}, token={}", userId, token);
                                    throw new RuntimeException("lock-renew-failed");
                                }
                            } catch (RuntimeException re) {
                                throw re;
                            } catch (Exception ex) {
                                log.error("账户锁续约异常, userId={}", userId, ex);
                            }
                        },
                        LOCK_RENEW_INTERVAL_MS,
                        LOCK_RENEW_INTERVAL_MS,
                        TimeUnit.MILLISECONDS);

                try {
                    action.run();
                    return;
                } finally {
                    watchdog.cancel(false);
                    try {
                        Long released = (Long) redisCache.redisTemplate.execute(
                                UNLOCK_SCRIPT, Collections.singletonList(lockKey), token);
                        if (released == null || released == 0L) {
                            log.warn("账户锁释放时已非当前持有者（可能已超时被抢占）, userId={}, token={}", userId, token);
                        }
                    } catch (Exception ex) {
                        log.error("账户锁释放异常, userId={}", userId, ex);
                    }
                }
            }
            try {
                TimeUnit.SECONDS.sleep(1);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                throw new ServiceException("系统繁忙");
            }
        }
        log.warn("账户锁获取超时, userId={}", userId);
        throw new ServiceException("系统繁忙");
    }

    private int casBalanceFrozen(
            Long userId,
            BigDecimal balanceDelta,
            BigDecimal frozenDelta,
            BigDecimal balanceMinIfNegative,
            BigDecimal consumptionDelta) {
        BigDecimal balanceMin = null;
        BigDecimal frozenMin = null;
        BigDecimal consumptionMin = null;
        if (balanceDelta != null && balanceDelta.signum() < 0) {
            balanceMin = balanceMinIfNegative != null ? balanceMinIfNegative : balanceDelta.abs();
        }
        if (frozenDelta != null && frozenDelta.signum() < 0) {
            frozenMin = frozenDelta.abs();
        }
        if (consumptionDelta != null && consumptionDelta.signum() < 0) {
            consumptionMin = consumptionDelta.abs();
        }
        return rightHandUserProfileMapper.casDeltaUpdate(
                userId, balanceDelta, frozenDelta, consumptionDelta, balanceMin, frozenMin, consumptionMin);
    }

    private boolean isBelowBalanceReminderThreshold(BigDecimal afterBalance) {
        WechatNotifyConfig config = wechatNotifyConfigService.getConfig();
        BigDecimal threshold =
                config.getBalanceReminderThreshold() == null ? BigDecimal.ZERO : config.getBalanceReminderThreshold();
        return afterBalance != null && afterBalance.compareTo(threshold) < 0;
    }

    private void notifyLowBalanceIfNeeded(
            boolean shouldNotify, Long userId, String bizType, String bizName, BigDecimal requiredAmount) {
        if (!shouldNotify) {
            return;
        }
        wechatNotifyService.notifyBalanceInsufficient(userId, bizType, null, requiredAmount);
    }

    private RightHandUserProfile getProfileInternal(Long userId) {
        RightHandUserProfile profile = rightHandUserProfileService.getOne(Wrappers.<RightHandUserProfile>lambdaQuery()
                .eq(RightHandUserProfile::getUserId, userId)
                .eq(RightHandUserProfile::getDelFlag, "0")
                .last("limit 1"));
        if (profile == null) {
            log.error("账户档案缺失或已删除, userId={}", userId);
            throw new ServiceException("账户不存在");
        }
        return profile;
    }

    private void saveBalanceLog(
            Long userId,
            String changeType,
            BigDecimal amount,
            BigDecimal beforeBalance,
            BigDecimal afterBalance,
            String traceId,
            String bizType,
            String bizName) {
        saveBalanceLog(userId, changeType, amount, beforeBalance, afterBalance, traceId, bizType, bizName, null);
    }

    private void saveBalanceLog(
            Long userId,
            String changeType,
            BigDecimal amount,
            BigDecimal beforeBalance,
            BigDecimal afterBalance,
            String traceId,
            String bizType,
            String bizName,
            String modelCode) {
        RightHandBalanceLog balanceLog = new RightHandBalanceLog();
        balanceLog.setUserId(userId);
        balanceLog.setChangeType(changeType);
        balanceLog.setAmount(BillingConstants.normalizeAccountAmount(amount));
        balanceLog.setBeforeBalance(BillingConstants.normalizeAccountAmount(beforeBalance));
        balanceLog.setAfterBalance(BillingConstants.normalizeAccountAmount(afterBalance));
        balanceLog.setRelatedId(traceId);
        balanceLog.setBizType(bizType);
        balanceLog.setBizName(bizName);
        balanceLog.setModelCode(modelCode);
        balanceLog.setDelFlag("0");
        balanceLog.setCreateTime(DateUtils.getNowDate());
        rightHandBalanceLogService.save(balanceLog);
    }
}
