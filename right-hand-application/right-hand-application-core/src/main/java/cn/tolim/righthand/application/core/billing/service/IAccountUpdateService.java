package cn.tolim.righthand.application.core.billing.service;

import cn.tolim.righthand.support.i18n.Messages;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;

public interface IAccountUpdateService {

    enum WalletLedgerEvidenceState {
        EMPTY,
        VALID,
        INVALID
    }

    record WalletLedgerEvidence(
            String traceId,
            WalletLedgerEvidenceState state,
            Long userId,
            BigDecimal frozenAmount,
            BigDecimal grossConsumedAmount,
            BigDecimal settleRefundedAmount,
            BigDecimal unfrozenAmount,
            BigDecimal settleUnfrozenAmount,
            BigDecimal netConsumedAmount) {
        public boolean valid() {
            return state == WalletLedgerEvidenceState.VALID;
        }

        public boolean empty() {
            return state == WalletLedgerEvidenceState.EMPTY;
        }
    }

    void freeze(Long userId, BigDecimal amount, String traceId, String bizType, String bizName);

    void freeze(Long userId, BigDecimal amount, String traceId, String bizType, String bizName, String modelCode);

    boolean hasFreezeRecord(String traceId);

    boolean hasRefundRecord(String traceId);

    boolean hasConsumeRecord(String traceId);

    WalletLedgerEvidence inspectLedger(String traceId);

    default Map<String, WalletLedgerEvidence> inspectLedgerBatch(Collection<String> traceIds) {
        throw new UnsupportedOperationException(
                Messages.get("error.application_core.billing.service.i_account_update_service.1"));
    }

    BigDecimal resolveFrozenAmount(String traceId, BigDecimal fallbackAmount);

    void settle(Long userId, BigDecimal amount, String traceId, String bizType, String bizName);

    BigDecimal resolveConsumedAmount(String traceId, BigDecimal fallbackAmount);

    void refund(Long userId, BigDecimal amount, String traceId, String bizType, String bizName);

    void settleRefundFromFrozen(Long userId, BigDecimal amount, String traceId, String bizType, String bizName);

    void settleRefund(Long userId, BigDecimal amount, String traceId, String bizType, String bizName);

    void directConsume(Long userId, BigDecimal amount, String traceId, String bizType, String bizName);

    BigDecimal settleExtraCharge(Long userId, BigDecimal extra, String traceId, String bizType, String bizName);

    cn.tolim.righthand.application.core.platform.domain.RightHandUserProfile getProfile(Long userId);

    void precheckBalance(Long userId, BigDecimal amount);

    void adminAdjust(Long userId, BigDecimal delta, String traceId, String bizName);

    void reward(Long userId, BigDecimal amount, String traceId, String bizType, String bizName);
}
