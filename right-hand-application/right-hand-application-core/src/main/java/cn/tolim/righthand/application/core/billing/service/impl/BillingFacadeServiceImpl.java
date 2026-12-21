package cn.tolim.righthand.application.core.billing.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews.ReservationView;
import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.billing.enums.BillingConstants;
import cn.tolim.righthand.application.core.billing.enums.MeterType;
import cn.tolim.righthand.application.core.billing.enums.TextSettleStatus;
import cn.tolim.righthand.application.core.billing.model.BillingRule;
import cn.tolim.righthand.application.core.billing.model.BillingSnapshot;
import cn.tolim.righthand.application.core.billing.service.AssistantBillingBudgetService;
import cn.tolim.righthand.application.core.billing.service.BillingAmountCalculator;
import cn.tolim.righthand.application.core.billing.service.BillingFacadeService;
import cn.tolim.righthand.application.core.billing.service.BillingPreHoldCalculationService;
import cn.tolim.righthand.application.core.billing.service.BillingRuleResolver;
import cn.tolim.righthand.application.core.billing.service.IAccountUpdateService;
import cn.tolim.righthand.application.core.billing.util.AssistantMediaQuoteDigest;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.provider.ProviderUsageSupport;
import cn.tolim.righthand.application.core.media.provider.TextFailureBillingPolicy;
import cn.tolim.righthand.application.core.media.service.IMediaBillingService;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class BillingFacadeServiceImpl implements BillingFacadeService {

    private final BillingAmountCalculator billingAmountCalculator;
    private final BillingPreHoldCalculationService billingPreHoldCalculationService;
    private final BillingRuleResolver billingRuleResolver;
    private final IMediaBillingService mediaBillingService;
    private final RightHandMediaTaskMapper rightHandMediaTaskMapper;
    private final IAccountUpdateService accountUpdateService;
    private final AssistantBillingBudgetService assistantBillingBudgetService;

    private static final String DATETIME_FORMAT = "yyyy-MM-dd HH:mm:ss";
    private static final DateTimeFormatter DATETIME_FORMATTER = DateTimeFormatter.ofPattern(DATETIME_FORMAT);

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void prepareBilling(RightHandMediaTask task, AiModelConfigVo modelConfig, BillingInput billingInput) {
        prepareBillingInternal(task, modelConfig, billingInput, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void prepareBilling(
            RightHandMediaTask task,
            AiModelConfigVo modelConfig,
            BillingInput billingInput,
            BigDecimal authorizedPreHoldCap) {
        BillingBudgetContext budgetContext = billingInput == null ? null : billingInput.getBudgetContext();
        boolean budgetManaged = task != null && BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType());
        if (budgetContext != null || budgetManaged) {
            throw new ServiceException("Legacy pre-hold cap cannot authorize a budget-managed task");
        }
        if (authorizedPreHoldCap != null && authorizedPreHoldCap.signum() < 0) {
            throw new ServiceException("Legacy pre-hold cap is invalid");
        }
        prepareBillingInternal(task, modelConfig, billingInput, authorizedPreHoldCap);
    }

    private void prepareBillingInternal(
            RightHandMediaTask task,
            AiModelConfigVo modelConfig,
            BillingInput billingInput,
            BigDecimal authorizedPreHoldCap) {
        BillingBudgetContext budgetContext = billingInput == null ? null : billingInput.getBudgetContext();
        boolean assistantTask = task != null && BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType());
        if (assistantTask && budgetContext == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.1"));
        }
        if (budgetContext != null && (!budgetContext.isRunAuthorizationMode() || !assistantTask)) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.2"));
        }
        BigDecimal adjustedAmount = null;
        try {
            if (billingInput.isInputMetadataPending())
                throw new ServiceException(
                        Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.3"));
            BillingCalcResult calcResult = billingPreHoldCalculationService.calculate(modelConfig, billingInput);
            if (!calcResult.isMatched()) {
                log.error(Messages.get(
                        "log.application_core.billing.service.impl.billing_facade_service_impl.1",
                        modelConfig.getModelCode(),
                        calcResult.getErrorMessage()));
                throw new ServiceException(
                        Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.4"));
            }

            adjustedAmount = calcResult.getAmount();
            if (authorizedPreHoldCap != null && adjustedAmount.compareTo(authorizedPreHoldCap) > 0) {
                throw new ServiceException("Calculated pre-hold exceeds the legacy authorized cap");
            }
            if (authorizedPreHoldCap != null && calcResult.getSnapshot() != null) {
                calcResult.getSnapshot().setAuthorizedChargeCap(authorizedPreHoldCap);
            }
            String meterType =
                    calcResult.getSnapshot() != null ? calcResult.getSnapshot().getMeterType() : "UNKNOWN";
            log.info(Messages.get(
                    "log.application_core.billing.service.impl.billing_facade_service_impl.2",
                    modelConfig.getModelCode(),
                    meterType,
                    calcResult.getAmount(),
                    adjustedAmount));
            if ("TOKEN".equals(meterType)) {
                log.info(Messages.get(
                        "log.application_core.billing.service.impl.billing_facade_service_impl.3", adjustedAmount));
            }

            if (billingInput != null && billingInput.getParams() != null) {
                task.setBillingParamJson(JSONUtil.toJsonStr(billingInput.getParams()));
            }
            if (budgetContext != null && calcResult.getSnapshot() == null) {
                throw new ServiceException(
                        Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.5"));
            }
            if (budgetContext != null) {
                String requestDigest = AssistantMediaQuoteDigest.requestDigestFromJson(task.getRequestJson());
                String quoteDigest = AssistantMediaQuoteDigest.quoteDigest(
                        budgetContext.getQuoteId(),
                        requestDigest,
                        budgetContext.getQuoteExpiresAt(),
                        modelConfig,
                        billingInput,
                        calcResult);
                calcResult.getSnapshot().setRequestDigest(requestDigest);
                calcResult.getSnapshot().setQuoteId(budgetContext.getQuoteId());
                calcResult.getSnapshot().setQuoteDigest(quoteDigest);
                calcResult.getSnapshot().setQuoteExpiresAt(budgetContext.getQuoteExpiresAt());
                calcResult
                        .getSnapshot()
                        .setAuthorizedChargeCap(AssistantMediaQuoteDigest.quotedUpperBound(adjustedAmount));
                assistantBillingBudgetService.verifyPreHold(
                        budgetContext, task, adjustedAmount, calcResult.getSnapshot());
            }
            if (calcResult.getSnapshot() != null) {
                task.setBillingSnapshotJson(JSONUtil.toJsonStr(calcResult.getSnapshot()));
            }

            AiModelConfigVo overrideConfig = copyWithAmount(modelConfig, adjustedAmount);

            mediaBillingService.prepareBilling(task, overrideConfig);
            if (budgetContext != null) {
                ReservationView reserved = assistantBillingBudgetService.markReserved(budgetContext, task, "system");
                calcResult.getSnapshot().setBillingReservationRevision(reserved.getRevision());
                task.setBillingSnapshotJson(JSONUtil.toJsonStr(calcResult.getSnapshot()));
            }
        } catch (RuntimeException failure) {
            if (budgetContext != null) {
                try {
                    assistantBillingBudgetService.compensatePreHoldFailure(
                            budgetContext, task, adjustedAmount, "system");
                } catch (RuntimeException compensationFailure) {
                    failure.addSuppressed(compensationFailure);
                    log.error(
                            Messages.get(
                                    "log.application_core.billing.service.impl.billing_facade_service_impl.4",
                                    task == null ? null : task.getId()),
                            compensationFailure);
                }
            }
            throw failure;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void prepareServiceBilling(
            RightHandMediaTask task, BillingCalcResult calculation, BillingBudgetContext context) {
        if (task == null
                || calculation == null
                || !calculation.isMatched()
                || calculation.getAmount() == null
                || calculation.getAmount().signum() < 0
                || calculation.getSnapshot() == null
                || context == null
                || !context.isRunAuthorizationMode()
                || !BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType())
                || !Objects.equals(
                        task.getModelName(), calculation.getSnapshot().getModelName())
                || !Objects.equals(
                        calculation.getAmount(), calculation.getSnapshot().getPreHoldAmount())) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.6"));
        }
        try {
            assistantBillingBudgetService.verifyPreHold(
                    context, task, calculation.getAmount(), calculation.getSnapshot());
            AiModelConfigVo charge = new AiModelConfigVo();
            charge.setModelCode(task.getModelName());
            charge.setCostCredits(calculation.getAmount());
            mediaBillingService.prepareBilling(task, charge);
            ReservationView reserved = assistantBillingBudgetService.markReserved(context, task, "system");
            calculation.getSnapshot().setBillingReservationRevision(reserved.getRevision());
            task.setBillingSnapshotJson(JSONUtil.toJsonStr(calculation.getSnapshot()));
        } catch (RuntimeException failure) {
            try {
                assistantBillingBudgetService.compensatePreHoldFailure(
                        context, task, calculation.getAmount(), "system");
            } catch (RuntimeException compensationFailure) {
                failure.addSuppressed(compensationFailure);
                log.error(
                        Messages.get(
                                "log.application_core.billing.service.impl.billing_facade_service_impl.5",
                                task.getId()),
                        compensationFailure);
            }
            throw failure;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean settleBilling(RightHandMediaTask task, Map<String, Object> usageData) {
        if (failedText(task)) {
            usageData = failedTextUsage(task, usageData);
            if (!ProviderUsageSupport.hasAnyProviderUsage(usageData)) {
                return refundBilling(task);
            }
        }
        boolean settled = doSettleBilling(task, usageData);
        if (settled) {
            assistantBillingBudgetService.settleFromMediaTask(task, "system");
        }
        return settled;
    }

    private boolean failedText(RightHandMediaTask task) {
        return task != null && "TEXT".equalsIgnoreCase(task.getMediaType()) && "FAILED".equals(task.getStatus());
    }

    private Map<String, Object> failedTextUsage(RightHandMediaTask task, Map<String, Object> current) {
        Map<String, Object> actual = ProviderUsageSupport.actualUsage(
                ProviderUsageSupport.merge(TextFailureBillingPolicy.observedUsage(task.getErrorDetailJson()), current));
        BillingSnapshot saved = parseSnapshot(task.getBillingSnapshotJson());
        if (saved != null
                && (Boolean.TRUE.equals(saved.getHasAnyProviderUsage())
                        || Boolean.TRUE.equals(saved.getProviderUsageCaptured()))) {
            if (saved.getActualInputTokens() != null) actual.putIfAbsent("input_tokens", saved.getActualInputTokens());
            if (saved.getActualOutputTokens() != null)
                actual.putIfAbsent("output_tokens", saved.getActualOutputTokens());
            if (saved.getActualCachedInputTokens() != null)
                actual.putIfAbsent("cached_input_tokens", saved.getActualCachedInputTokens());
            if (saved.getActualCacheWriteInputTokens() != null)
                actual.putIfAbsent("cache_write_input_tokens", saved.getActualCacheWriteInputTokens());
            if (saved.getActualReasoningTokens() != null)
                actual.putIfAbsent("reasoning_tokens", saved.getActualReasoningTokens());
            actual.putIfAbsent("input_usage_complete", Boolean.TRUE.equals(saved.getInputUsageComplete()));
            actual.putIfAbsent("output_usage_complete", Boolean.TRUE.equals(saved.getOutputUsageComplete()));
            actual.putIfAbsent("provider_usage_captured", Boolean.TRUE.equals(saved.getProviderUsageCaptured()));
        }
        return ProviderUsageSupport.actualUsage(actual);
    }

    private boolean doSettleBilling(RightHandMediaTask task, Map<String, Object> usageData) {
        BillingSnapshot snapshot = parseSnapshot(task.getBillingSnapshotJson());
        if (snapshot != null && "PROVIDER".equals(snapshot.getPayerType())) {
            return settleOperatorBilling(task, snapshot, usageData);
        }
        MeterType meterType = snapshot != null ? MeterType.of(snapshot.getMeterType()) : null;
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_facade_service_impl.6", task.getId(), meterType));

        if (meterType == MeterType.PER_IMAGE) {
            return settleImageBilling(task, snapshot, usageData);
        }

        if (failedText(task)
                || meterType == MeterType.TOKEN
                || meterType == MeterType.PER_SECOND
                || meterType == MeterType.PER_MINUTE
                || meterType == MeterType.PER_CREDIT) {
        } else {
            boolean result = mediaBillingService.settleBilling(task);
            if (result) {
                task.setActualCost(task.getFrozenAmount());
                updateTaskSnapshotActualCost(task, task.getFrozenAmount());
            }
            return result;
        }

        boolean settleResult = mediaBillingService.settleBilling(task);
        if (!settleResult) {
            return false;
        }

        boolean casSuccess = casTextSettleStatus(task.getId(), TextSettleStatus.INIT, TextSettleStatus.PROCESSING);
        if (!casSuccess) {
            syncTextSettleStatusFromDb(task);
            log.info(Messages.get(
                    "log.application_core.billing.service.impl.billing_facade_service_impl.7",
                    task.getId(),
                    task.getTextSettleStatus()));
            return true;
        }
        task.setTextSettleStatus(TextSettleStatus.PROCESSING);

        try {
            Map<String, Object> effectiveUsage = usageData;
            if (!failedText(task) && meterType == MeterType.TOKEN && !hasCompleteTokenUsage(effectiveUsage)) {
                log.error(Messages.get(
                        "log.application_core.billing.service.impl.billing_facade_service_impl.8",
                        task.getId(),
                        task.getModelName()));
            }

            BigDecimal preHoldAmount = task.getFrozenAmount();
            BillingCalcResult settleCalc = failedText(task)
                    ? billingAmountCalculator.calculateFailedTextSettleAmount(
                            preHoldAmount, task.getBillingSnapshotJson(), effectiveUsage)
                    : billingAmountCalculator.calculateSettleAmount(
                            preHoldAmount, task.getBillingSnapshotJson(), effectiveUsage);

            BigDecimal actualAmount = BillingConstants.normalizeAccountAmount(settleCalc.getAmount());
            logTextSettleSummary(task, snapshot, settleCalc, preHoldAmount, actualAmount, effectiveUsage);

            if (settleCalc.getSnapshot() != null) {
                settleCalc.getSnapshot().setSettleTime(LocalDateTime.now().format(DATETIME_FORMATTER));
            }

            boolean partialExtraCharge = false;

            if (actualAmount != null && actualAmount.compareTo(preHoldAmount) < 0) {
                BigDecimal refundAmount = preHoldAmount.subtract(actualAmount);
                String refundDesc = switch (meterType) {
                    case PER_MINUTE -> "按分钟差额退款";
                    case PER_SECOND -> "按秒差额退款";
                    case PER_CREDIT -> "供应商积分差额退款";
                    default -> "文本生成差额退款";
                };
                refundDifference(task.getUserId(), refundAmount, task.getBillingTraceId(), refundDesc);
                task.setActualCost(actualAmount);
                if (settleCalc.getSnapshot() != null) {
                    settleCalc.getSnapshot().setActualAmount(actualAmount);
                    settleCalc.getSnapshot().setRefundAmount(refundAmount);
                }
                log.info(Messages.get(
                        "log.application_core.billing.service.impl.billing_facade_service_impl.9",
                        meterType,
                        task.getUserId(),
                        task.getId(),
                        preHoldAmount,
                        actualAmount,
                        refundAmount));
                logTextRefundSummary(task, snapshot, preHoldAmount, actualAmount, refundAmount);
            } else if (meterType == MeterType.TOKEN
                    && actualAmount != null
                    && actualAmount.compareTo(preHoldAmount) > 0) {
                BigDecimal extraRequired = actualAmount.subtract(preHoldAmount);
                if (!allowsExtraCharge(snapshot)) {
                    task.setActualCost(preHoldAmount);
                    if (settleCalc.getSnapshot() != null) {
                        settleCalc.getSnapshot().setActualAmount(preHoldAmount);
                        settleCalc.getSnapshot().setRefundAmount(BigDecimal.ZERO);
                        settleCalc.getSnapshot().setExtraChargeRequired(extraRequired);
                        settleCalc.getSnapshot().setExtraChargeActual(BigDecimal.ZERO);
                        settleCalc.getSnapshot().setPartialExtraCharge(Boolean.FALSE);
                    }
                    log.info(Messages.get(
                            "log.application_core.billing.service.impl.billing_facade_service_impl.10",
                            task.getId(),
                            preHoldAmount,
                            actualAmount));
                } else {
                    BigDecimal actualExtraCharged = accountUpdateService.settleExtraCharge(
                            task.getUserId(), extraRequired, task.getBillingTraceId(), "settle_extra", "TOKEN超预扣补扣");
                    boolean partial = actualExtraCharged.compareTo(extraRequired) < 0;
                    partialExtraCharge = partial;
                    BigDecimal finalSettled = preHoldAmount.add(actualExtraCharged);
                    task.setActualCost(finalSettled);
                    if (settleCalc.getSnapshot() != null) {
                        settleCalc.getSnapshot().setActualAmount(finalSettled);
                        settleCalc.getSnapshot().setRefundAmount(BigDecimal.ZERO);
                        settleCalc.getSnapshot().setExtraChargeRequired(extraRequired);
                        settleCalc.getSnapshot().setExtraChargeActual(actualExtraCharged);
                        settleCalc.getSnapshot().setPartialExtraCharge(partial);
                    }
                    logTokenExtraCharge(
                            task,
                            snapshot,
                            meterType,
                            preHoldAmount,
                            actualAmount,
                            extraRequired,
                            actualExtraCharged,
                            partial,
                            finalSettled);
                }
            } else {
                task.setActualCost(preHoldAmount);
                if (settleCalc.getSnapshot() != null) {
                    settleCalc.getSnapshot().setActualAmount(preHoldAmount);
                    settleCalc.getSnapshot().setRefundAmount(BigDecimal.ZERO);
                }
            }

            if (settleCalc.getSnapshot() != null) {
                task.setBillingSnapshotJson(JSONUtil.toJsonStr(settleCalc.getSnapshot()));
            }

            String targetStatus = partialExtraCharge ? TextSettleStatus.PARTIAL_DONE : TextSettleStatus.DONE;
            boolean doneCas = casTextSettleStatus(task.getId(), TextSettleStatus.PROCESSING, targetStatus);
            if (!doneCas) {
                log.warn(Messages.get(
                        "log.application_core.billing.service.impl.billing_facade_service_impl.11",
                        targetStatus,
                        task.getId()));
                forceSetTextSettleStatus(task.getId(), targetStatus);
            }
            task.setTextSettleStatus(targetStatus);
            if (partialExtraCharge) {
                log.info(Messages.get(
                        "log.application_core.billing.service.impl.billing_facade_service_impl.12",
                        task.getId(),
                        task.getUserId()));
            }
        } catch (Exception e) {
            try {
                casTextSettleStatus(task.getId(), TextSettleStatus.PROCESSING, TextSettleStatus.INIT);
                task.setTextSettleStatus(TextSettleStatus.INIT);
            } catch (Exception ex) {
                log.error(
                        Messages.get(
                                "log.application_core.billing.service.impl.billing_facade_service_impl.13",
                                task.getId()),
                        ex);
            }
            throw e;
        }

        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void prepareOperatorBilling(
            RightHandMediaTask task, AiModelConfigVo modelConfig, BillingInput billingInput, Long adminId) {
        if (billingInput.isInputMetadataPending())
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.3"));
        if (billingInput.getBudgetContext() != null) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.7"));
        }
        if (adminId == null || adminId <= 0 || !Objects.equals(task.getUserId(), -adminId)) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.8"));
        }
        BillingCalcResult calculation = billingPreHoldCalculationService.calculate(modelConfig, billingInput);
        if (!calculation.isMatched()
                || calculation.getSnapshot() == null
                || calculation.getSnapshot().getBaseAmount() == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.4"));
        }
        BillingSnapshot snapshot = calculation.getSnapshot();
        snapshot.setPayerType("PROVIDER");
        snapshot.setPayerAdminId(adminId);
        snapshot.setProviderEstimatedCostCny(snapshot.getBaseAmount());
        snapshot.setPreHoldAmount(BigDecimal.ZERO);
        task.setBillingSnapshotJson(JSONUtil.toJsonStr(snapshot));
        task.setBillingParamJson(JSONUtil.toJsonStr(billingInput.getParams()));
        mediaBillingService.prepareBilling(task, copyWithAmount(modelConfig, BigDecimal.ZERO));
    }

    private boolean settleOperatorBilling(
            RightHandMediaTask task, BillingSnapshot snapshot, Map<String, Object> usageData) {
        if (snapshot.getPayerAdminId() == null
                || !Objects.equals(task.getUserId(), -snapshot.getPayerAdminId())
                || task.getFrozenAmount() == null
                || task.getFrozenAmount().signum() != 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.8"));
        }
        if (!mediaBillingService.settleBilling(task)) return false;
        if ("TOKEN".equals(snapshot.getMeterType())) {
            BillingSnapshot costSnapshot = JSONUtil.toBean(JSONUtil.toJsonStr(snapshot), BillingSnapshot.class);
            costSnapshot.setIsFree(false);
            BillingCalcResult calculation = billingAmountCalculator.calculateSettleAmount(
                    BigDecimal.ZERO, JSONUtil.toJsonStr(costSnapshot), usageData);
            if (calculation.getSnapshot() != null) {
                Boolean userFree = snapshot.getIsFree();
                BeanUtil.copyProperties(calculation.getSnapshot(), snapshot);
                snapshot.setIsFree(userFree);
                snapshot.setPreHoldAmount(BigDecimal.ZERO);
            }
        } else if ("SKU_PACKAGE".equals(snapshot.getMeterType())) {
            snapshot.setProviderActualCostCny(snapshot.getProviderEstimatedCostCny());
        } else if ("PER_CHAR".equals(snapshot.getMeterType())
                && usageData != null
                && usageData.get("usage_characters") != null) {
            try {
                BigDecimal chars = new BigDecimal(String.valueOf(usageData.get("usage_characters")));
                BillingRule rule = billingRuleResolver.parseRule(copySnapshotConfig(snapshot));
                if (chars.signum() >= 0 && chars.scale() <= 0 && rule != null && rule.getSkus() != null) {
                    snapshot.setProviderActualCharacters(chars.longValueExact());
                    rule.getSkus().stream()
                            .filter(sku -> Objects.equals(sku.getSkuCode(), snapshot.getSkuCode()))
                            .filter(sku -> sku.getPricePerChar() != null
                                    && sku.getPricePerChar().signum() >= 0)
                            .findFirst()
                            .ifPresent(sku -> snapshot.setProviderActualCostCny(chars.multiply(sku.getPricePerChar())
                                    .add(
                                            snapshot.getFixedSurcharge() == null
                                                    ? BigDecimal.ZERO
                                                    : snapshot.getFixedSurcharge())));
                }
            } catch (RuntimeException ignored) {
                log.info(Messages.get(
                        "log.application_core.billing.service.impl.billing_facade_service_impl.14", task.getId()));
            }
        }
        snapshot.setActualAmount(BigDecimal.ZERO);
        snapshot.setRefundAmount(BigDecimal.ZERO);
        snapshot.setTextSettleDone(true);
        snapshot.setSettleTime(LocalDateTime.now().format(DATETIME_FORMATTER));
        task.setActualCost(BigDecimal.ZERO);
        task.setBillingSnapshotJson(JSONUtil.toJsonStr(snapshot));
        return true;
    }

    private AiModelConfigVo copySnapshotConfig(BillingSnapshot snapshot) {
        AiModelConfigVo config = new AiModelConfigVo();
        config.setModelCode(snapshot.getModelName());
        config.setBillingMode(snapshot.getBillingMode());
        config.setBillingRuleJson(snapshot.getBillingRuleJson());
        return config;
    }

    private boolean allowsExtraCharge(BillingSnapshot snapshot) {
        if (snapshot == null
                || snapshot.getAuthorizedChargeCap() != null
                || CharSequenceUtil.isBlank(snapshot.getBillingRuleJson())) {
            return false;
        }
        try {
            AiModelConfigVo config = new AiModelConfigVo();
            config.setBillingMode(BillingConstants.MODE_SKU);
            config.setBillingRuleJson(snapshot.getBillingRuleJson());
            BillingRule rule = billingRuleResolver.parseRule(config);
            return rule != null
                    && rule.getSettleRule() != null
                    && rule.getSettleRule().isAllowExtraCharge();
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.billing.service.impl.billing_facade_service_impl.15",
                            snapshot.getModelName()),
                    e);
            return false;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean refundBilling(RightHandMediaTask task) {
        if (failedText(task) && "SETTLING".equals(task.getBillingStatus())) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.9"));
        }
        if (failedText(task)
                && "SUCCESS".equals(task.getBillingStatus())
                && task.getActualCost() != null
                && task.getActualCost().signum() > 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.10"));
        }
        boolean refunded = doRefundBilling(task);
        if (refunded) {
            assistantBillingBudgetService.refundFromMediaTask(task, "system");
        }
        return refunded;
    }

    private boolean doRefundBilling(RightHandMediaTask task) {
        BillingSnapshot snapshotForLog = task == null ? null : parseSnapshot(task.getBillingSnapshotJson());
        MeterType meterType = snapshotForLog != null ? MeterType.of(snapshotForLog.getMeterType()) : null;
        BigDecimal preHoldAmount =
                task != null && task.getFrozenAmount() != null ? task.getFrozenAmount() : BigDecimal.ZERO;
        boolean result = mediaBillingService.refundBilling(task);
        if (result) {
            task.setActualCost(BigDecimal.ZERO);
            if (failedText(task) && snapshotForLog != null) {
                snapshotForLog.setActualAmount(BigDecimal.ZERO);
                snapshotForLog.setRefundAmount(preHoldAmount);
                snapshotForLog.setTextSettleDone(true);
                snapshotForLog.setSettleTime(LocalDateTime.now().format(DATETIME_FORMATTER));
                task.setBillingSnapshotJson(JSONUtil.toJsonStr(snapshotForLog));
                task.setTextSettleStatus(TextSettleStatus.DONE);
            }
            String refundReason = task != null && CharSequenceUtil.isNotBlank(task.getErrorMessage())
                    ? task.getErrorMessage()
                    : "task_failed_full_refund";
            log.info(Messages.get(
                    "log.application_core.billing.service.impl.billing_facade_service_impl.16",
                    task != null ? task.getId() : null,
                    meterType,
                    preHoldAmount,
                    preHoldAmount,
                    refundReason));
            if (meterType == MeterType.PER_IMAGE && snapshotForLog != null) {
                BigDecimal unitPrice =
                        snapshotForLog.getUnitPrice() != null ? snapshotForLog.getUnitPrice() : BigDecimal.ZERO;
                int expectedCount =
                        snapshotForLog.getExpectedImageCount() != null ? snapshotForLog.getExpectedImageCount() : 0;
                BigDecimal finalMultiplier = resolveFinalMultiplierFromSnapshot(snapshotForLog);
                logImageRefundSummary(
                        task,
                        snapshotForLog,
                        unitPrice,
                        expectedCount,
                        finalMultiplier,
                        preHoldAmount,
                        BigDecimal.ZERO,
                        preHoldAmount,
                        refundReason);
            }
        }
        return result;
    }

    private BigDecimal resolveFinalMultiplierFromSnapshot(BillingSnapshot snapshot) {
        if (snapshot != null
                && snapshot.getFinalBillingMultiplier() != null
                && snapshot.getFinalBillingMultiplier().compareTo(BigDecimal.ZERO) > 0) {
            return snapshot.getFinalBillingMultiplier();
        }
        return BigDecimal.ONE;
    }

    private boolean casTextSettleStatus(Long taskId, String expected, String target) {
        int rows = rightHandMediaTaskMapper.update(
                null,
                Wrappers.<RightHandMediaTask>lambdaUpdate()
                        .eq(RightHandMediaTask::getId, taskId)
                        .eq(RightHandMediaTask::getTextSettleStatus, expected)
                        .set(RightHandMediaTask::getTextSettleStatus, target));
        return rows > 0;
    }

    private void forceSetTextSettleStatus(Long taskId, String target) {
        rightHandMediaTaskMapper.update(
                null,
                Wrappers.<RightHandMediaTask>lambdaUpdate()
                        .eq(RightHandMediaTask::getId, taskId)
                        .set(RightHandMediaTask::getTextSettleStatus, target));
    }

    private void syncTextSettleStatusFromDb(RightHandMediaTask task) {
        RightHandMediaTask fresh = rightHandMediaTaskMapper.selectOne(Wrappers.<RightHandMediaTask>lambdaQuery()
                .eq(RightHandMediaTask::getId, task.getId())
                .select(RightHandMediaTask::getId, RightHandMediaTask::getTextSettleStatus));
        if (fresh != null) {
            task.setTextSettleStatus(fresh.getTextSettleStatus());
        }
    }

    private boolean hasCompleteTokenUsage(Map<String, Object> usage) {
        if (usage == null || usage.isEmpty()) {
            return false;
        }
        if (usage.containsKey("provider_usage_captured")
                && !Boolean.parseBoolean(String.valueOf(usage.get("provider_usage_captured")))) {
            return false;
        }
        if (usage.containsKey("input_usage_complete")
                && !Boolean.parseBoolean(String.valueOf(usage.get("input_usage_complete")))) {
            return false;
        }
        if (usage.containsKey("output_usage_complete")
                && !Boolean.parseBoolean(String.valueOf(usage.get("output_usage_complete")))) {
            return false;
        }
        boolean hasInput = usage.containsKey("input_tokens") || usage.containsKey("prompt_tokens");
        boolean hasOutput = usage.containsKey("output_tokens") || usage.containsKey("completion_tokens");
        return hasInput && hasOutput;
    }

    private int safeToInt(Object value) {
        if (value == null) {
            return 0;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException e) {
            log.warn(Messages.get("log.application_core.billing.service.impl.billing_facade_service_impl.17", value));
            return 0;
        }
    }

    private int resolveCharToTokenRatioFromTask(RightHandMediaTask task) {
        BillingSnapshot snapshot = parseSnapshot(task.getBillingSnapshotJson());
        if (snapshot != null && snapshot.getBillingRuleJson() != null) {
            try {
                com.fasterxml.jackson.databind.ObjectMapper om = new com.fasterxml.jackson.databind.ObjectMapper();
                cn.tolim.righthand.application.core.billing.model.BillingRule rule = om.readValue(
                        snapshot.getBillingRuleJson(),
                        cn.tolim.righthand.application.core.billing.model.BillingRule.class);
                if (rule.getSettleRule() != null && rule.getSettleRule().getCharToTokenRatio() > 0) {
                    return rule.getSettleRule().getCharToTokenRatio();
                }
            } catch (Exception e) {
                log.warn(
                        Messages.get("log.application_core.billing.service.impl.billing_amount_calculator_impl.40"), e);
            }
        }
        return BillingConstants.DEFAULT_CHAR_TO_TOKEN_RATIO;
    }

    private static int ceilDiv(int a, int b) {
        if (b <= 0) {
            return a;
        }
        return (a + b - 1) / b;
    }

    private boolean settleImageBilling(
            RightHandMediaTask task, BillingSnapshot snapshot, Map<String, Object> usageData) {
        boolean settled = mediaBillingService.settleBilling(task);
        if (!settled) {
            return false;
        }

        BigDecimal preHoldAmount = task.getFrozenAmount() == null ? BigDecimal.ZERO : task.getFrozenAmount();
        int actualImageCount = resolveActualImageCount(snapshot, usageData);
        BigDecimal unitPrice =
                snapshot != null && snapshot.getUnitPrice() != null ? snapshot.getUnitPrice() : BigDecimal.ZERO;
        BigDecimal finalMultiplier = resolveFinalMultiplierFromSnapshot(snapshot);
        BigDecimal inputMediaBase = snapshot != null
                        && snapshot.getInputMediaAmount() != null
                        && snapshot.getInputMediaAmount().compareTo(BigDecimal.ZERO) > 0
                ? snapshot.getInputMediaAmount()
                : BigDecimal.ZERO;

        BigDecimal imageBase = imageOutputPixelBase(snapshot, usageData, actualImageCount, unitPrice);
        BigDecimal actualAmount = imageBase.add(inputMediaBase).multiply(finalMultiplier);
        actualAmount = BillingConstants.normalizeAccountAmount(actualAmount);
        if (actualAmount.compareTo(preHoldAmount) > 0) {
            log.info(Messages.get(
                    "log.application_core.billing.service.impl.billing_facade_service_impl.18",
                    task.getId(),
                    preHoldAmount,
                    actualAmount));
            actualAmount = preHoldAmount;
        }
        BigDecimal refundAmount = preHoldAmount.subtract(actualAmount);
        logImageSettleSummary(
                task,
                snapshot,
                unitPrice,
                actualImageCount,
                finalMultiplier,
                preHoldAmount,
                actualAmount,
                refundAmount.max(BigDecimal.ZERO),
                usageData);
        if (refundAmount.compareTo(BigDecimal.ZERO) > 0) {
            refundDifference(task.getUserId(), refundAmount, task.getBillingTraceId(), "图片生成差额退款");
            log.info(Messages.get(
                    "log.application_core.billing.service.impl.billing_facade_service_impl.19",
                    task.getUserId(),
                    task.getId(),
                    preHoldAmount,
                    actualAmount,
                    refundAmount,
                    actualImageCount));
            logImageRefundSummary(
                    task,
                    snapshot,
                    unitPrice,
                    actualImageCount,
                    finalMultiplier,
                    preHoldAmount,
                    actualAmount,
                    refundAmount,
                    "image_settle_refund_diff");
        }

        task.setActualCost(actualAmount);
        if (snapshot != null) {
            snapshot.setActualImageCount(actualImageCount);
            snapshot.setSettledImageCount(actualImageCount);
            snapshot.setActualAmount(actualAmount);
            snapshot.setRefundAmount(refundAmount);
            snapshot.setSettleTime(LocalDateTime.now().format(DATETIME_FORMATTER));
            task.setBillingSnapshotJson(JSONUtil.toJsonStr(snapshot));
        } else {
            updateTaskSnapshotActualCost(task, actualAmount);
        }
        return true;
    }

    private BigDecimal imageOutputPixelBase(
            BillingSnapshot snapshot, Map<String, Object> usageData, int actualCount, BigDecimal maximumUnitPrice) {
        if (snapshot == null || snapshot.getBillingRuleJson() == null) {
            return maximumUnitPrice.multiply(BigDecimal.valueOf(actualCount));
        }
        cn.tolim.righthand.application.core.billing.model.BillingRule rule;
        try {
            rule = com.alibaba.fastjson2.JSON.parseObject(
                    snapshot.getBillingRuleJson(), cn.tolim.righthand.application.core.billing.model.BillingRule.class);
        } catch (RuntimeException invalid) {
            return maximumUnitPrice.multiply(BigDecimal.valueOf(actualCount));
        }
        var tiers = rule == null || rule.getSettleRule() == null
                ? null
                : rule.getSettleRule().getImageOutputPixelTiers();
        if (tiers == null || tiers.isEmpty()) {
            return maximumUnitPrice.multiply(BigDecimal.valueOf(actualCount));
        }
        Object rawPixels = usageData == null ? null : usageData.get("outputImagePixels");
        if (!(rawPixels instanceof java.util.List<?> pixels) || pixels.size() != actualCount) {
            return maximumUnitPrice.multiply(BigDecimal.valueOf(actualCount));
        }
        BigDecimal total = BigDecimal.ZERO;
        for (Object raw : pixels) {
            if (!(raw instanceof Number number) || number.longValue() <= 0) {
                return maximumUnitPrice.multiply(BigDecimal.valueOf(actualCount));
            }
            long pixelCount = number.longValue();
            BigDecimal price = null;
            for (var tier : tiers) {
                if (tier == null || tier.getPrice() == null || tier.getPrice().signum() < 0) continue;
                if (tier.getMaxPixels() == null || pixelCount <= tier.getMaxPixels()) {
                    price = tier.getPrice();
                    break;
                }
            }
            if (price == null) return maximumUnitPrice.multiply(BigDecimal.valueOf(actualCount));
            total = total.add(price.min(maximumUnitPrice));
        }
        return total;
    }

    private int resolveActualImageCount(BillingSnapshot snapshot, Map<String, Object> usageData) {
        if (usageData != null) {
            Object a = usageData.get("actualImageCount");
            if (a != null) {
                int v = safeToInt(a);
                if (v > 0) {
                    return v;
                }
            }
            Object b = usageData.get("resultCount");
            if (b != null) {
                int v = safeToInt(b);
                if (v > 0) {
                    return v;
                }
            }
        }
        if (snapshot != null && snapshot.getActualImageCount() != null && snapshot.getActualImageCount() > 0) {
            return snapshot.getActualImageCount();
        }
        return 1;
    }

    private void refundDifference(Long userId, BigDecimal refundAmount, String traceId, String tip) {
        if (refundAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        accountUpdateService.settleRefund(userId, refundAmount, traceId, "settle_refund", tip);
    }

    private AiModelConfigVo copyWithAmount(AiModelConfigVo original, BigDecimal amount) {
        AiModelConfigVo copy = new AiModelConfigVo();
        copy.setId(original.getId());
        copy.setProviderId(original.getProviderId());
        copy.setModelCode(original.getModelCode());
        copy.setModelName(original.getModelName());
        copy.setModelType(original.getModelType());
        copy.setCostCredits(amount);
        copy.setApiVersion(original.getApiVersion());
        copy.setApiSuffix(original.getApiSuffix());
        copy.setPriority(original.getPriority());
        copy.setBillingMode(original.getBillingMode());
        copy.setBillingRuleJson(original.getBillingRuleJson());
        copy.setBillingVersion(original.getBillingVersion());
        copy.setIsFree(original.getIsFree());
        copy.setBaseUrl(original.getBaseUrl());
        copy.setApiKey(original.getApiKey());
        copy.setApiSecret(original.getApiSecret());
        copy.setProviderCode(original.getProviderCode());
        copy.setProviderName(original.getProviderName());
        return copy;
    }

    private BillingSnapshot parseSnapshot(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return JSONUtil.toBean(json, BillingSnapshot.class);
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.billing.service.impl.billing_facade_service_impl.20"), e);
            return null;
        }
    }

    private void updateTaskSnapshotActualCost(RightHandMediaTask task, BigDecimal actualCost) {
        BillingSnapshot snapshot = parseSnapshot(task.getBillingSnapshotJson());
        if (snapshot != null) {
            snapshot.setActualAmount(actualCost);
            snapshot.setSettleTime(LocalDateTime.now().format(DATETIME_FORMATTER));
            task.setBillingSnapshotJson(JSONUtil.toJsonStr(snapshot));
        }
    }

    private Object resolveSnapshotSize(BillingSnapshot snapshot) {
        if (snapshot == null || snapshot.getRequestParams() == null) {
            return null;
        }
        Object size = snapshot.getRequestParams().get("size");
        return size != null ? size : snapshot.getRequestParams().get("resolution");
    }

    private void logImageSettleSummary(
            RightHandMediaTask task,
            BillingSnapshot snapshot,
            BigDecimal unitPrice,
            int actualImageCount,
            BigDecimal finalMultiplier,
            BigDecimal preHoldAmount,
            BigDecimal actualAmount,
            BigDecimal refundAmount,
            Map<String, Object> usageData) {
        BigDecimal modelMultiplier = snapshot != null && snapshot.getModelBillingMultiplier() != null
                ? snapshot.getModelBillingMultiplier()
                : BigDecimal.ONE;
        BigDecimal globalMultiplier = snapshot != null && snapshot.getGlobalBillingMultiplier() != null
                ? snapshot.getGlobalBillingMultiplier()
                : BigDecimal.ONE;
        BigDecimal baseAmount = unitPrice.multiply(BigDecimal.valueOf(actualImageCount));
        BigDecimal rawActualBeforeCap = baseAmount.multiply(finalMultiplier);
        Integer expectedImageCount = snapshot == null ? null : snapshot.getExpectedImageCount();
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_facade_service_impl.21",
                task.getId(),
                task.getUserId(),
                snapshot == null ? task.getModelName() : snapshot.getModelName(),
                snapshot == null ? null : snapshot.getBillingMode(),
                snapshot == null ? null : snapshot.getSkuCode(),
                snapshot == null ? null : snapshot.getSkuName(),
                snapshot == null ? null : snapshot.getGenerateMode(),
                resolveSnapshotSize(snapshot)));
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_facade_service_impl.22",
                expectedImageCount,
                actualImageCount,
                unitPrice,
                baseAmount,
                unitPrice,
                actualImageCount));
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_facade_service_impl.23",
                modelMultiplier,
                globalMultiplier,
                finalMultiplier));
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_facade_service_impl.24",
                rawActualBeforeCap,
                baseAmount,
                finalMultiplier,
                preHoldAmount,
                actualAmount,
                refundAmount));
        if (usageData != null && usageData.containsKey("total_tokens")) {
            log.info(Messages.get(
                    "log.application_core.billing.service.impl.billing_facade_service_impl.25",
                    task.getId(),
                    usageData.get("prompt_tokens"),
                    usageData.get("completion_tokens"),
                    usageData.get("input_tokens"),
                    usageData.get("output_tokens"),
                    usageData.get("total_tokens")));
        }
    }

    private void logImageRefundSummary(
            RightHandMediaTask task,
            BillingSnapshot snapshot,
            BigDecimal unitPrice,
            int imageCount,
            BigDecimal finalMultiplier,
            BigDecimal preHoldAmount,
            BigDecimal actualAmount,
            BigDecimal refundAmount,
            String reason) {
        BigDecimal modelMultiplier = snapshot != null && snapshot.getModelBillingMultiplier() != null
                ? snapshot.getModelBillingMultiplier()
                : BigDecimal.ONE;
        BigDecimal globalMultiplier = snapshot != null && snapshot.getGlobalBillingMultiplier() != null
                ? snapshot.getGlobalBillingMultiplier()
                : BigDecimal.ONE;
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_facade_service_impl.26",
                task.getId(),
                task.getUserId(),
                snapshot == null ? task.getModelName() : snapshot.getModelName(),
                snapshot == null ? null : snapshot.getBillingMode(),
                snapshot == null ? null : snapshot.getSkuCode(),
                snapshot == null ? null : snapshot.getSkuName(),
                reason));
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_facade_service_impl.27",
                imageCount,
                unitPrice,
                modelMultiplier,
                globalMultiplier,
                finalMultiplier));
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_facade_service_impl.28",
                preHoldAmount,
                actualAmount,
                refundAmount));
    }

    private void logTextSettleSummary(
            RightHandMediaTask task,
            BillingSnapshot snapshot,
            BillingCalcResult settleCalc,
            BigDecimal preHoldAmount,
            BigDecimal actualAmount,
            Map<String, Object> usageData) {
        BillingSnapshot settleSnapshot = settleCalc.getSnapshot() == null ? snapshot : settleCalc.getSnapshot();
        BigDecimal refundAmount = preHoldAmount.subtract(actualAmount);
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_facade_service_impl.29",
                task.getId(),
                task.getUserId(),
                settleSnapshot == null ? null : settleSnapshot.getModelName(),
                settleSnapshot == null ? null : settleSnapshot.getBillingMode(),
                settleSnapshot == null ? null : settleSnapshot.getSkuCode(),
                settleSnapshot == null ? null : settleSnapshot.getSkuName(),
                resolveUsageSource(usageData)));
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_facade_service_impl.30",
                settleSnapshot == null ? null : settleSnapshot.getActualInputTokens(),
                settleSnapshot == null ? null : settleSnapshot.getActualOutputTokens(),
                settleSnapshot == null ? null : settleSnapshot.getModelBillingMultiplier(),
                settleSnapshot == null ? null : settleSnapshot.getGlobalBillingMultiplier(),
                settleSnapshot == null ? null : settleSnapshot.getFinalBillingMultiplier()));
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_facade_service_impl.31",
                actualAmount,
                preHoldAmount,
                refundAmount.max(BigDecimal.ZERO)));
    }

    private void logTextRefundSummary(
            RightHandMediaTask task,
            BillingSnapshot snapshot,
            BigDecimal preHoldAmount,
            BigDecimal actualAmount,
            BigDecimal refundAmount) {
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_facade_service_impl.32",
                task.getId(),
                task.getUserId(),
                snapshot == null ? null : snapshot.getModelName(),
                snapshot == null ? null : snapshot.getSkuCode(),
                preHoldAmount,
                actualAmount,
                refundAmount,
                preHoldAmount,
                actualAmount));
    }

    private void logTokenExtraCharge(
            RightHandMediaTask task,
            BillingSnapshot snapshot,
            MeterType meterType,
            BigDecimal preHoldAmount,
            BigDecimal actualAmount,
            BigDecimal extraRequired,
            BigDecimal actualExtraCharged,
            boolean partial,
            BigDecimal finalSettled) {
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_facade_service_impl.33",
                task.getId(),
                task.getUserId(),
                meterType,
                snapshot == null ? task.getModelName() : snapshot.getModelName(),
                preHoldAmount,
                actualAmount,
                extraRequired,
                extraRequired,
                actualExtraCharged,
                partial,
                finalSettled));
        if (partial) {
            log.info(Messages.get(
                    "log.application_core.billing.service.impl.billing_facade_service_impl.34",
                    task.getId(),
                    task.getUserId(),
                    extraRequired,
                    actualExtraCharged));
        }
    }

    @Override
    public int retryPartialExtraCharges(int batchSize) {
        int safeBatch = Math.max(1, Math.min(batchSize <= 0 ? 50 : batchSize, 500));
        List<RightHandMediaTask> tasks = rightHandMediaTaskMapper.selectList(Wrappers.<RightHandMediaTask>lambdaQuery()
                .eq(RightHandMediaTask::getTextSettleStatus, TextSettleStatus.PARTIAL_DONE)
                .select(
                        RightHandMediaTask::getId,
                        RightHandMediaTask::getUserId,
                        RightHandMediaTask::getBillingTraceId,
                        RightHandMediaTask::getBillingSnapshotJson,
                        RightHandMediaTask::getFrozenAmount,
                        RightHandMediaTask::getActualCost)
                .last("LIMIT " + safeBatch));
        int processed = 0;
        for (RightHandMediaTask task : tasks) {
            try {
                boolean ok = retryPartialForMediaTask(task);
                if (ok) {
                    processed++;
                }
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.billing.service.impl.billing_facade_service_impl.35",
                                task.getId()),
                        e);
            }
        }
        if (processed > 0) {
            log.info(Messages.get(
                    "log.application_core.billing.service.impl.billing_facade_service_impl.36",
                    tasks.size(),
                    processed));
        }
        return processed;
    }

    private boolean retryPartialForMediaTask(RightHandMediaTask task) {
        BillingSnapshot snapshot = parseSnapshot(task.getBillingSnapshotJson());
        if (snapshot == null
                || snapshot.getExtraChargeRequired() == null
                || snapshot.getExtraChargeRequired().compareTo(BigDecimal.ZERO) <= 0) {
            log.warn(Messages.get(
                    "log.application_core.billing.service.impl.billing_facade_service_impl.37", task.getId()));
            return false;
        }
        BigDecimal extraRequired = snapshot.getExtraChargeRequired();

        BigDecimal totalCharged = accountUpdateService.settleExtraCharge(
                task.getUserId(), extraRequired, task.getBillingTraceId(), "settle_extra", "TOKEN追补");
        boolean fullyCharged = totalCharged.compareTo(extraRequired) >= 0;
        BigDecimal preHold = task.getFrozenAmount() != null ? task.getFrozenAmount() : BigDecimal.ZERO;
        BigDecimal finalSettled = preHold.add(totalCharged);

        snapshot.setExtraChargeActual(totalCharged);
        snapshot.setPartialExtraCharge(!fullyCharged);
        snapshot.setActualAmount(finalSettled);
        String updatedSnapshotJson = JSONUtil.toJsonStr(snapshot);

        String targetStatus = fullyCharged ? TextSettleStatus.DONE : TextSettleStatus.PARTIAL_DONE;
        int rows = rightHandMediaTaskMapper.update(
                null,
                Wrappers.<RightHandMediaTask>lambdaUpdate()
                        .eq(RightHandMediaTask::getId, task.getId())
                        .eq(RightHandMediaTask::getTextSettleStatus, TextSettleStatus.PARTIAL_DONE)
                        .set(RightHandMediaTask::getTextSettleStatus, targetStatus)
                        .set(RightHandMediaTask::getActualCost, finalSettled)
                        .set(RightHandMediaTask::getBillingSnapshotJson, updatedSnapshotJson));
        if (rows > 0) {
            log.info(Messages.get(
                    "log.application_core.billing.service.impl.billing_facade_service_impl.38",
                    task.getId(),
                    task.getUserId(),
                    extraRequired,
                    totalCharged,
                    fullyCharged,
                    finalSettled));
        }
        return rows > 0;
    }

    private String resolveUsageSource(Map<String, Object> usageData) {
        if (usageData == null || usageData.isEmpty()) {
            return "EMPTY";
        }
        if (usageData.get("input_tokens") != null
                || usageData.get("output_tokens") != null
                || usageData.get("prompt_tokens") != null
                || usageData.get("completion_tokens") != null) {
            return "PROVIDER_REAL_USAGE";
        }
        if (usageData.get("input_tokens_estimate") != null || usageData.get("output_tokens_estimate") != null) {
            return "TOKEN_ESTIMATE";
        }
        if (usageData.get("total_chars_estimate") != null || usageData.get("output_chars_estimate") != null) {
            return "CHAR_ESTIMATE";
        }
        return "UNKNOWN";
    }
}
