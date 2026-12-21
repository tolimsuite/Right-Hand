package cn.tolim.righthand.application.core.billing.service;

import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.billing.enums.TextSettleStatus;
import cn.tolim.righthand.application.core.billing.model.BillingSnapshot;
import cn.tolim.righthand.application.core.media.reconciliation.SynchronousExecutionFailureEvidence;
import cn.tolim.righthand.application.core.platform.domain.RightHandBalanceLog;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.MediaExecutionPermitMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandBalanceLogMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ExistingTextSettlementRecovery {
    private final RightHandMediaTaskMapper tasks;
    private final RightHandBalanceLogMapper logs;
    private final MediaExecutionPermitMapper permits;
    private final IAccountUpdateService accounts;
    private final AssistantBillingBudgetService budgets;

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public boolean recover(RightHandMediaTask original, RightHandMediaTask terminal) {
        if (original == null
                || terminal == null
                || !"TEXT".equals(original.getMediaType())
                || !"PENDING".equals(original.getStatus())
                || !"FAILED".equals(terminal.getStatus())
                || !"FROZEN".equals(original.getBillingStatus())
                || !"FROZEN".equals(terminal.getBillingStatus())
                || original.getActualCost() != null
                || original.getBillingTraceId() == null
                || original.getResponseJson() != null
                        && !original.getResponseJson().isBlank()
                || original.getResultText() != null && !original.getResultText().isBlank()
                || !Objects.equals(original.getId(), terminal.getId())
                || !Objects.equals(original.getUserId(), terminal.getUserId())
                || !Objects.equals(original.getBillingTraceId(), terminal.getBillingTraceId())
                || !Objects.equals(original.getExecutionPermitToken(), terminal.getExecutionPermitToken())
                || SynchronousExecutionFailureEvidence.capture(
                                original, permits.selectByToken(original.getExecutionPermitToken()))
                        == null) return false;
        var ledger = accounts.inspectLedger(original.getBillingTraceId());
        if (!SettledTextLedgerEvidence.matches(original, ledger)) return false;
        var entries = logs.selectList(Wrappers.<RightHandBalanceLog>lambdaQuery()
                .eq(RightHandBalanceLog::getRelatedId, original.getBillingTraceId())
                .last("LIMIT 16 FOR UPDATE"));
        var amounts = java.util.Map.of(
                "freeze",
                ledger.frozenAmount().negate(),
                "consume",
                ledger.grossConsumedAmount().negate(),
                "settle_refund",
                ledger.settleRefundedAmount());
        if (entries.size() != amounts.size()
                || entries.stream()
                                .map(RightHandBalanceLog::getChangeType)
                                .distinct()
                                .count()
                        != amounts.size()
                || entries.stream()
                        .anyMatch(entry -> entry.getChangeType() == null
                                || !Objects.equals(entry.getUserId(), ledger.userId())
                                || !"0".equals(entry.getDelFlag())
                                || !amounts.containsKey(entry.getChangeType())
                                || entry.getAmount() == null
                                || amounts.get(entry.getChangeType()).compareTo(entry.getAmount()) != 0))
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.existing_text_settlement_recovery.1"));
        if (tasks.selectCount(Wrappers.<RightHandMediaTask>lambdaQuery()
                        .eq(RightHandMediaTask::getBillingTraceId, original.getBillingTraceId()))
                != 1L)
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.existing_text_settlement_recovery.2"));
        BillingSnapshot snapshot = JSONUtil.toBean(terminal.getBillingSnapshotJson(), BillingSnapshot.class);
        if (snapshot == null)
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.existing_text_settlement_recovery.3"));
        snapshot.setActualAmount(ledger.netConsumedAmount());
        snapshot.setRefundAmount(ledger.settleRefundedAmount());
        snapshot.setTextSettleDone(true);
        snapshot.setSettlementRecoverySource(SettledTextLedgerEvidence.SOURCE);
        snapshot.setSettlementRecoveryLedgerDigest(SettledTextLedgerEvidence.digest(ledger));
        terminal.setActualCost(ledger.netConsumedAmount());
        terminal.setBillingStatus("SUCCESS");
        terminal.setTextSettleStatus(TextSettleStatus.DONE);
        terminal.setBillingSnapshotJson(JSONUtil.toJsonStr(snapshot));
        int changed = tasks.update(
                null,
                Wrappers.<RightHandMediaTask>lambdaUpdate()
                        .eq(RightHandMediaTask::getId, terminal.getId())
                        .eq(RightHandMediaTask::getStatus, "FAILED")
                        .eq(RightHandMediaTask::getBillingStatus, "FROZEN")
                        .isNull(RightHandMediaTask::getActualCost)
                        .eq(RightHandMediaTask::getBillingTraceId, original.getBillingTraceId())
                        .set(RightHandMediaTask::getActualCost, terminal.getActualCost())
                        .set(RightHandMediaTask::getBillingStatus, "SUCCESS")
                        .set(RightHandMediaTask::getTextSettleStatus, TextSettleStatus.DONE)
                        .set(RightHandMediaTask::getBillingSnapshotJson, terminal.getBillingSnapshotJson()));
        if (changed != 1)
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.existing_text_settlement_recovery.4"));
        budgets.recoverSettledTextFromLedger(terminal, ledger, "system");
        return true;
    }
}
