package cn.tolim.righthand.application.core.billing.service;

import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.billing.enums.TextSettleStatus;
import cn.tolim.righthand.application.core.billing.model.BillingSnapshot;
import cn.tolim.righthand.application.core.media.provider.ProviderUsageSupport;
import cn.tolim.righthand.application.core.media.provider.TextFailureBillingPolicy;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceResponseMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class TextFailureRefundService {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final RightHandMediaTaskMapper tasks;
    private final IAccountUpdateService accounts;
    private final AssistantBillingBudgetService budgets;
    private final PlatformTransactionManager transactionManager;

    public record Preview(
            String taskId,
            String traceId,
            BigDecimal originalAmount,
            BigDecimal alreadyRefunded,
            BigDecimal remainingAmount) {}

    public Preview preview(Long taskId) {
        RightHandMediaTask task = tasks.selectById(taskId);
        eligible(task);
        IAccountUpdateService.WalletLedgerEvidence ledger = ledger(task.getBillingTraceId());
        if (ledger == null)
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.text_failure_refund_service.1"));
        validateLedger(task, ledger, ledger.grossConsumedAmount());
        return view(task, ledger);
    }

    @Transactional(rollbackFor = Exception.class)
    public Preview refund(Long taskId, String expectedTrace, BigDecimal expectedAmount, String operator) {
        RightHandMediaTask task = tasks
                .selectList(Wrappers.<RightHandMediaTask>lambdaQuery()
                        .eq(RightHandMediaTask::getId, taskId)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        BillingSnapshot snapshot = eligible(task);
        if (!Objects.equals(task.getBillingTraceId(), expectedTrace)
                || expectedAmount == null
                || expectedAmount.signum() <= 0
                || expectedAmount.scale() > 4) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.text_failure_refund_service.2"));
        }
        IAccountUpdateService.WalletLedgerEvidence before = ledger(expectedTrace);
        validateLedger(task, before, expectedAmount);
        budgets.verifySettledTextRefund(task, expectedAmount);
        if (before.netConsumedAmount().signum() == 0
                && expectedAmount.compareTo(Objects.requireNonNullElse(
                                snapshot.getFailedTextRefundOriginalAmount(), BigDecimal.ZERO))
                        == 0
                && task.getActualCost() != null
                && task.getActualCost().signum() == 0) {
            budgets.correctSettledTextRefund(task, expectedAmount, before, operator);
            return view(task, before);
        }
        if (task.getActualCost() == null || task.getActualCost().compareTo(expectedAmount) != 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.text_failure_refund_service.3"));
        }
        accounts.settleRefund(
                task.getUserId(), expectedAmount, expectedTrace, "text_failed_no_usage_refund", "文本明确失败无用量按原消费流水退回");
        IAccountUpdateService.WalletLedgerEvidence after = ledger(expectedTrace);
        validateLedger(task, after, expectedAmount);
        if (after.netConsumedAmount().signum() != 0)
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.text_failure_refund_service.4"));
        budgets.correctSettledTextRefund(task, expectedAmount, after, operator);
        snapshot.setFailedTextRefundOriginalAmount(expectedAmount);
        snapshot.setFailedTextRefundOperator(operator);
        snapshot.setFailedTextRefundTime(LocalDateTime.now().toString());
        snapshot.setActualAmount(BigDecimal.ZERO);
        snapshot.setRefundAmount(task.getFrozenAmount());
        snapshot.setTextSettleDone(true);
        task.setActualCost(BigDecimal.ZERO);
        task.setTextSettleStatus(TextSettleStatus.DONE);
        task.setBillingSnapshotJson(JSONUtil.toJsonStr(snapshot));
        task.setUpdateBy(operator);
        task.setUpdateTime(new Date());
        tasks.updateById(task);
        return view(task, after);
    }

    private BillingSnapshot eligible(RightHandMediaTask task) {
        if (task == null
                || !"TEXT".equalsIgnoreCase(task.getMediaType())
                || !"FAILED".equals(task.getStatus())
                || !"SUCCESS".equals(task.getBillingStatus())
                || task.getUserId() == null
                || task.getUserId() <= 0
                || task.getBillingTraceId() == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.text_failure_refund_service.5"));
        }
        try {
            BillingSnapshot snapshot = JSONUtil.toBean(task.getBillingSnapshotJson(), BillingSnapshot.class);
            var error = JSON.readTree(task.getErrorDetailJson());
            int status = error.path("providerHttpStatus").asInt(0);
            String errorCode = error.path("errorCode").asText();
            boolean confirmedFailure = status >= 400 && status <= 599
                    || "TASK_INTERRUPTED".equals(errorCode)
                    || "PROVIDER_BALANCE_INSUFFICIENT".equals(errorCode);
            if (!confirmedFailure
                    || snapshot == null
                    || SettledTextLedgerEvidence.SOURCE.equals(snapshot.getSettlementRecoverySource())
                    || Boolean.TRUE.equals(snapshot.getHasAnyProviderUsage())
                    || Boolean.TRUE.equals(snapshot.getProviderUsageCaptured())
                    || snapshot.getActualInputTokens() != null
                    || snapshot.getActualOutputTokens() != null
                    || "USAGE_OBSERVED".equals(error.path("providerCallOutcome").asText())
                    || ProviderUsageSupport.hasAnyProviderUsage(
                            TextFailureBillingPolicy.observedUsage(task.getErrorDetailJson()))
                    || task.getResponseJson() != null
                            && ProviderUsageSupport.hasAnyProviderUsage(
                                    TokenDanceResponseMapper.usage(JSON.readTree(task.getResponseJson())))) {
                throw new ServiceException(
                        Messages.get("error.application_core.billing.service.text_failure_refund_service.6"));
            }
            return snapshot;
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.text_failure_refund_service.7"));
        }
    }

    private IAccountUpdateService.WalletLedgerEvidence ledger(String trace) {
        TransactionTemplate read = new TransactionTemplate(transactionManager);
        read.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        read.setReadOnly(true);
        return read.execute(status -> accounts.inspectLedger(trace));
    }

    private void validateLedger(
            RightHandMediaTask task, IAccountUpdateService.WalletLedgerEvidence ledger, BigDecimal amount) {
        if (ledger == null
                || !ledger.valid()
                || amount == null
                || amount.signum() <= 0
                || !Objects.equals(task.getUserId(), ledger.userId())
                || !Objects.equals(task.getBillingTraceId(), ledger.traceId())
                || ledger.grossConsumedAmount().compareTo(amount) != 0
                || ledger.frozenAmount().compareTo(amount) != 0
                || task.getFrozenAmount() == null
                || task.getFrozenAmount().compareTo(amount) != 0
                || ledger.unfrozenAmount().signum() != 0
                || ledger.settleUnfrozenAmount().signum() != 0
                || !(ledger.settleRefundedAmount().signum() == 0
                        || ledger.settleRefundedAmount().compareTo(amount) == 0)) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.text_failure_refund_service.8"));
        }
    }

    private Preview view(RightHandMediaTask task, IAccountUpdateService.WalletLedgerEvidence ledger) {
        return new Preview(
                String.valueOf(task.getId()),
                task.getBillingTraceId(),
                ledger.grossConsumedAmount(),
                ledger.settleRefundedAmount(),
                ledger.netConsumedAmount());
    }
}
