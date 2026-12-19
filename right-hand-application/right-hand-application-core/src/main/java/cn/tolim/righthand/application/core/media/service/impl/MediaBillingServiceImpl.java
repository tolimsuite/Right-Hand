package cn.tolim.righthand.application.core.media.service.impl;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import cn.tolim.righthand.application.core.billing.enums.BillingConstants;
import cn.tolim.righthand.application.core.billing.error.BillingBalanceErrors;
import cn.tolim.righthand.application.core.billing.service.BillingRecordMetadataService;
import cn.tolim.righthand.application.core.billing.service.IAccountUpdateService;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.enums.MediaBillingStatus;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.provider.TextFailureBillingPolicy;
import cn.tolim.righthand.application.core.media.service.IMediaBillingService;
import cn.tolim.righthand.application.core.notify.service.IWechatNotifyService;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class MediaBillingServiceImpl implements IMediaBillingService {

    @Autowired
    private RightHandMediaTaskMapper rightHandMediaTaskMapper;

    @Autowired
    private IAccountUpdateService accountUpdateService;

    @Autowired
    private org.springframework.beans.factory.ObjectProvider<
                    cn.tolim.righthand.application.core.billing.service.BillingFacadeService>
            billingFacade;

    @Autowired
    private BillingRecordMetadataService billingRecordMetadataService;

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private IWechatNotifyService wechatNotifyService;

    @Autowired(required = false)
    private cn.tolim.righthand.application.core.media.service.MediaTaskAnomalyRegistry anomalyRegistry;

    private static final String BILLING_LOCK_PREFIX = "media:billing:lock:";

    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    @Override
    public void prepareBilling(RightHandMediaTask task, AiModelConfigVo modelConfig) {
        Long userId = task.getUserId();
        if (userId == null) {
            task.setBillingStatus(MediaBillingStatus.INIT.name());
            return;
        }

        boolean stableBudgetTrace = StrUtil.isNotBlank(task.getBillingTraceId())
                && BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType());
        if (StrUtil.isNotBlank(task.getBillingTraceId())
                && (!stableBudgetTrace || MediaBillingStatus.FROZEN.name().equals(task.getBillingStatus()))) {
            return;
        }

        String traceId = StrUtil.blankToDefault(task.getBillingTraceId(), IdUtil.fastSimpleUUID());
        task.setBillingTraceId(traceId);

        BigDecimal frozenAmount = modelConfig.getCostCredits() == null
                ? BigDecimal.ZERO
                : BillingConstants.normalizeAccountAmount(modelConfig.getCostCredits());

        if (frozenAmount.compareTo(BigDecimal.ZERO) <= 0) {
            task.setBillingStatus(MediaBillingStatus.FROZEN.name());
            task.setFrozenAmount(BigDecimal.ZERO);
            return;
        }

        String lockKey = BILLING_LOCK_PREFIX + task.getId();
        String lockToken = UUID.randomUUID().toString();
        Boolean locked = redisCache.redisTemplate.opsForValue().setIfAbsent(lockKey, lockToken, 30, TimeUnit.SECONDS);
        if (locked == null || !locked) {
            log.warn("计费幂等锁获取失败, taskId={}", task.getId());
            throw new ServiceException("系统繁忙");
        }

        try {
            String bizName = billingRecordMetadataService.buildMediaBizName(task);
            accountUpdateService.freeze(
                    userId,
                    frozenAmount,
                    traceId,
                    "create",
                    bizName,
                    StrUtil.blankToDefault(modelConfig.getModelCode(), task.getModelName()));

            if (stableBudgetTrace) {
                frozenAmount = accountUpdateService.resolveFrozenAmount(traceId, frozenAmount);
            }
            task.setFrozenAmount(frozenAmount);
            task.setBillingStatus(MediaBillingStatus.FROZEN.name());

            log.info("预冻结成功, userId={}, traceId={}, frozenAmount={}", userId, traceId, frozenAmount);
        } catch (ServiceException e) {
            if (BillingBalanceErrors.isPreholdNotEnough(e)) {
                task.setBillingStatus(MediaBillingStatus.FAILED.name());
                Long bizId = task.getBizTaskId() != null ? task.getBizTaskId() : task.getId();
                String bizType = task.getBizTaskType() != null ? task.getBizTaskType() : "media";
                wechatNotifyService.notifyBalanceInsufficient(userId, bizType, bizId, frozenAmount);
            }
            throw e;
        } finally {
            try {
                redisCache.redisTemplate.execute(UNLOCK_SCRIPT, Collections.singletonList(lockKey), lockToken);
            } catch (Exception ignore) {
                log.warn("计费幂等锁释放异常, taskId={}, lockKey={}", task.getId(), lockKey);
            }
        }
    }

    @Override
    public boolean settleBilling(RightHandMediaTask task) {
        String billingStatus = task.getBillingStatus();

        if (MediaBillingStatus.SUCCESS.name().equals(billingStatus)) {
            return true;
        }

        if (MediaBillingStatus.FROZEN.name().equals(billingStatus)) {
            int rows = casUpdateBillingStatus(
                    task.getId(), MediaBillingStatus.FROZEN.name(), MediaBillingStatus.SETTLING.name());
            if (rows == 0) {
                log.info("媒体结算CAS抢锁失败, taskId={}", task.getId());
                return false;
            }
            task.setBillingStatus(MediaBillingStatus.SETTLING.name());
        } else if (!MediaBillingStatus.SETTLING.name().equals(billingStatus)) {
            return true;
        }

        BigDecimal frozenAmount = task.getFrozenAmount();
        if (frozenAmount == null || frozenAmount.compareTo(BigDecimal.ZERO) <= 0) {
            int fastRows = casFinishBillingStatus(
                    task.getId(),
                    MediaBillingStatus.SETTLING.name(),
                    MediaBillingStatus.SUCCESS.name(),
                    BigDecimal.ZERO);
            if (fastRows > 0) {
                task.setBillingStatus(MediaBillingStatus.SUCCESS.name());
                task.setActualCost(BigDecimal.ZERO);
            }
            return true;
        }
        Long userId = task.getUserId();
        if (userId == null) {
            int fastRows = casFinishBillingStatus(
                    task.getId(),
                    MediaBillingStatus.SETTLING.name(),
                    MediaBillingStatus.SUCCESS.name(),
                    BigDecimal.ZERO);
            if (fastRows > 0) {
                task.setBillingStatus(MediaBillingStatus.SUCCESS.name());
                task.setActualCost(BigDecimal.ZERO);
            }
            return true;
        }

        String bizName = billingRecordMetadataService.buildMediaBizName(task);
        accountUpdateService.settle(userId, frozenAmount, task.getBillingTraceId(), "create", bizName + "结算");

        int finalRows = casFinishBillingStatus(
                task.getId(), MediaBillingStatus.SETTLING.name(), MediaBillingStatus.SUCCESS.name(), frozenAmount);
        if (finalRows > 0) {
            task.setBillingStatus(MediaBillingStatus.SUCCESS.name());
            task.setActualCost(frozenAmount);
            log.info("结算成功, userId={}, traceId={}, amount={}", userId, task.getBillingTraceId(), frozenAmount);
        } else {
            log.info("结算终态CAS失败（已被其他线程推进）, taskId={}", task.getId());
        }
        return true;
    }

    @Override
    public boolean refundBilling(RightHandMediaTask task) {
        String billingStatus = task.getBillingStatus();

        if (MediaBillingStatus.FAILED.name().equals(billingStatus)) {
            return true;
        }

        if (MediaBillingStatus.FROZEN.name().equals(billingStatus)) {
            int rows = casUpdateBillingStatus(
                    task.getId(), MediaBillingStatus.FROZEN.name(), MediaBillingStatus.REFUNDING.name());
            if (rows == 0) {
                log.info("媒体退回CAS抢锁失败, taskId={}", task.getId());
                return false;
            }
            task.setBillingStatus(MediaBillingStatus.REFUNDING.name());
        } else if (!MediaBillingStatus.REFUNDING.name().equals(billingStatus)) {
            return true;
        }

        BigDecimal frozenAmount = task.getFrozenAmount();
        if (frozenAmount == null || frozenAmount.compareTo(BigDecimal.ZERO) <= 0) {
            int fastRows = casFinishBillingStatus(
                    task.getId(),
                    MediaBillingStatus.REFUNDING.name(),
                    MediaBillingStatus.FAILED.name(),
                    BigDecimal.ZERO);
            if (fastRows > 0) {
                task.setBillingStatus(MediaBillingStatus.FAILED.name());
                task.setActualCost(BigDecimal.ZERO);
            }
            return true;
        }
        Long userId = task.getUserId();
        if (userId == null) {
            int fastRows = casFinishBillingStatus(
                    task.getId(),
                    MediaBillingStatus.REFUNDING.name(),
                    MediaBillingStatus.FAILED.name(),
                    BigDecimal.ZERO);
            if (fastRows > 0) {
                task.setBillingStatus(MediaBillingStatus.FAILED.name());
                task.setActualCost(BigDecimal.ZERO);
            }
            return true;
        }

        String bizName = billingRecordMetadataService.buildMediaBizName(task);
        accountUpdateService.refund(
                userId,
                frozenAmount,
                task.getBillingTraceId(),
                "refund",
                bizName + (MediaTaskStatus.CANCELLED.name().equals(task.getStatus()) ? "取消退回" : "失败退回"));

        int finalRows = casFinishBillingStatus(
                task.getId(), MediaBillingStatus.REFUNDING.name(), MediaBillingStatus.FAILED.name(), BigDecimal.ZERO);
        if (finalRows > 0) {
            task.setBillingStatus(MediaBillingStatus.FAILED.name());
            task.setActualCost(BigDecimal.ZERO);
            log.info("退回成功, userId={}, traceId={}, amount={}", userId, task.getBillingTraceId(), frozenAmount);
        } else {
            log.info("退回终态CAS失败（已被其他线程推进）, taskId={}", task.getId());
        }
        return true;
    }

    @Override
    public int retryStaleBillings(int batchSize) {
        int processed = 0;

        processed += retryByBillingStatus(MediaBillingStatus.SETTLING.name(), batchSize, true);

        processed += retryByBillingStatus(MediaBillingStatus.REFUNDING.name(), batchSize, false);

        processed += retryFrozenBatch(batchSize);

        return processed;
    }

    private int retryByBillingStatus(String billingStatus, int batchSize, boolean isSettle) {
        LambdaQueryWrapper<RightHandMediaTask> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandMediaTask::getBillingStatus, billingStatus);
        excludeBudgetManagedTasks(wrapper);
        wrapper.select(
                RightHandMediaTask::getId,
                RightHandMediaTask::getUserId,
                RightHandMediaTask::getBillingStatus,
                RightHandMediaTask::getFrozenAmount,
                RightHandMediaTask::getBillingTraceId,
                RightHandMediaTask::getStatus,
                RightHandMediaTask::getMediaType,
                RightHandMediaTask::getProjectId,
                RightHandMediaTask::getBizTaskType,
                RightHandMediaTask::getRequestJson);
        wrapper.lt(RightHandMediaTask::getUpdateTime, LocalDateTime.now().minusMinutes(2));
        wrapper.last("LIMIT " + batchSize);
        List<RightHandMediaTask> staleTasks = rightHandMediaTaskMapper.selectList(wrapper);

        int processed = 0;
        for (RightHandMediaTask task : staleTasks) {
            try {
                if (BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType())) {
                    log.warn("Skip legacy {} recovery for budget-managed task, taskId={}", billingStatus, task.getId());
                    continue;
                }
                boolean result;
                if ("FAILED".equals(task.getStatus()) && "TEXT".equalsIgnoreCase(task.getMediaType())) {
                    result = closeFailedTextBilling(task);
                } else if (isSettle) {
                    result = settleBilling(task);
                } else {
                    result = refundBilling(task);
                }
                if (result) {
                    processed++;
                    closeCompensatedAnomaly(task);
                }
            } catch (Exception e) {
                log.error("媒体补偿处理失败, billingStatus={}, taskId={}", billingStatus, task.getId(), e);
            }
        }
        return processed;
    }

    private int retryFrozenBatch(int batchSize) {
        LambdaQueryWrapper<RightHandMediaTask> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandMediaTask::getBillingStatus, MediaBillingStatus.FROZEN.name());
        excludeBudgetManagedTasks(wrapper);
        wrapper.in(RightHandMediaTask::getStatus, "SUCCEEDED", "FAILED");
        wrapper.select(
                RightHandMediaTask::getId,
                RightHandMediaTask::getUserId,
                RightHandMediaTask::getBillingStatus,
                RightHandMediaTask::getFrozenAmount,
                RightHandMediaTask::getBillingTraceId,
                RightHandMediaTask::getStatus,
                RightHandMediaTask::getMediaType,
                RightHandMediaTask::getUpstreamAcceptTime,
                RightHandMediaTask::getProtocol,
                RightHandMediaTask::getErrorDetailJson,
                RightHandMediaTask::getProjectId,
                RightHandMediaTask::getBizTaskType,
                RightHandMediaTask::getRequestJson);
        wrapper.lt(RightHandMediaTask::getUpdateTime, LocalDateTime.now().minusMinutes(2));
        wrapper.last("LIMIT " + batchSize);
        List<RightHandMediaTask> staleTasks = rightHandMediaTaskMapper.selectList(wrapper);

        if (staleTasks.isEmpty()) {
            return 0;
        }

        int processed = 0;
        for (RightHandMediaTask task : staleTasks) {
            try {
                boolean budgetManaged = BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType());
                if (budgetManaged) {
                    log.warn("Skip legacy FROZEN recovery for budget-managed task, taskId={}", task.getId());
                    continue;
                }
                boolean result;
                if ("FAILED".equals(task.getStatus()) && "TEXT".equalsIgnoreCase(task.getMediaType())) {
                    result = closeFailedTextBilling(task);
                } else if ("SUCCEEDED".equals(task.getStatus())) {
                    result = settleBilling(task);
                } else {
                    result = refundBilling(task);
                }
                if (result) {
                    processed++;
                    closeCompensatedAnomaly(task);
                }
            } catch (Exception e) {
                log.error("媒体FROZEN补偿失败, taskId={}", task.getId(), e);
            }
        }

        log.info("媒体FROZEN补偿完成: 扫描{}条, 成功{}条", staleTasks.size(), processed);
        return processed;
    }

    private boolean closeFailedTextBilling(RightHandMediaTask selected) {
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(selected.getId());
        if (task == null || !"FAILED".equals(task.getStatus()) || !"TEXT".equalsIgnoreCase(task.getMediaType()))
            return false;
        boolean done = billingFacade
                .getObject()
                .settleBilling(task, TextFailureBillingPolicy.observedUsage(task.getErrorDetailJson()));
        if (done) {
            rightHandMediaTaskMapper.update(
                    null,
                    Wrappers.<RightHandMediaTask>lambdaUpdate()
                            .eq(RightHandMediaTask::getId, task.getId())
                            .eq(RightHandMediaTask::getStatus, "FAILED")
                            .eq(RightHandMediaTask::getBillingTraceId, task.getBillingTraceId())
                            .set(RightHandMediaTask::getActualCost, task.getActualCost())
                            .set(RightHandMediaTask::getBillingSnapshotJson, task.getBillingSnapshotJson())
                            .set(RightHandMediaTask::getTextSettleStatus, task.getTextSettleStatus()));
        }
        return done;
    }

    private void excludeBudgetManagedTasks(LambdaQueryWrapper<RightHandMediaTask> wrapper) {
        wrapper.and(task -> task.isNull(RightHandMediaTask::getBizTaskType)
                .or()
                .notIn(
                        RightHandMediaTask::getBizTaskType,
                        BillingBudgetContext.ASSISTANT_BIZ_TASK_TYPE,
                        BillingBudgetContext.SKILL_BIZ_TASK_TYPE));
    }

    private void closeCompensatedAnomaly(RightHandMediaTask task) {
        if (anomalyRegistry == null
                || task == null
                || BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType())) {
            return;
        }
        RightHandMediaTask persisted = rightHandMediaTaskMapper.selectById(task.getId());
        if (persisted == null
                || !MediaTaskStatus.FAILED.name().equals(persisted.getStatus())
                || !MediaBillingStatus.FAILED.name().equals(persisted.getBillingStatus())) {
            return;
        }
        anomalyRegistry.resolveTerminal(persisted.getId(), persisted.getStatus(), "BILLING_COMPENSATED");
    }

    private int casUpdateBillingStatus(Long taskId, String expectedStatus, String targetStatus) {
        return rightHandMediaTaskMapper.update(
                null,
                new LambdaUpdateWrapper<RightHandMediaTask>()
                        .eq(RightHandMediaTask::getId, taskId)
                        .eq(RightHandMediaTask::getBillingStatus, expectedStatus)
                        .set(RightHandMediaTask::getBillingStatus, targetStatus)
                        .set(RightHandMediaTask::getUpdateTime, new java.util.Date()));
    }

    private int casFinishBillingStatus(Long taskId, String expectedStatus, String targetStatus, BigDecimal actualCost) {
        return rightHandMediaTaskMapper.update(
                null,
                new LambdaUpdateWrapper<RightHandMediaTask>()
                        .eq(RightHandMediaTask::getId, taskId)
                        .eq(RightHandMediaTask::getBillingStatus, expectedStatus)
                        .set(RightHandMediaTask::getBillingStatus, targetStatus)
                        .set(
                                RightHandMediaTask::getActualCost,
                                BillingConstants.normalizeAccountAmount(
                                        actualCost == null ? BigDecimal.ZERO : actualCost))
                        .set(RightHandMediaTask::getUpdateTime, new java.util.Date()));
    }
}
