package cn.tolim.righthand.application.core.rps.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface IExtractBillingService {

    record TextCallBillingContext(
            boolean mediaTaskBilling,
            String billingTraceId,
            String parentTaskType,
            String priorBillingTraceId,
            Long projectId,
            Long episodeId) {}

    record ResumeTaskState(
            String status, String errorMessage, String remark, String inputSnapshot, Integer totalCount) {}

    record ResumeTaskMutation(
            boolean replaceRemark,
            String remark,
            boolean replaceInputSnapshot,
            String inputSnapshot,
            boolean replaceTotalCount,
            Integer totalCount) {}

    record ResumeBillingContext(
            String priorBillingStatus,
            String priorTraceId,
            BigDecimal priorFrozenAmount,
            String priorBillingSnapshotJson,
            String priorBillingSnapshotRefJson,
            String priorBillingSnapshotStage,
            String resumeTraceId,
            ResumeTaskState resumeTaskState,
            String dispatchMode,
            Long dispatchIntentMillis,
            String rollbackState) {}

    record ResumeBillingRecovery(Long taskId, Long userId, ResumeBillingContext context) {}

    void prepareBilling(Long taskId, Long userId, BigDecimal frozenAmount, String billingSnapshotJson);

    TextCallBillingContext resolveTextCallBillingContext(Long taskId);

    void assertRollingTextCallExecution(Long taskId, Long userId, String expectedTraceId);

    void assertTextTaskBusinessCommit(Long taskId, Long userId, String expectedTraceId);

    Map<String, Object> aggregateTokenUsage(Long taskId);

    long findLatestExtractMediaTaskId(Long taskId);

    long findLatestBillingMediaTaskId(Long taskId);

    boolean settleBilling(Long taskId, Long userId, Map<String, Object> usageData, String expectedTraceId);

    boolean settleOrRefundAfterExecutionFailure(Long taskId, Long userId, String expectedTraceId);

    boolean refundBilling(Long taskId, Long userId, String expectedTraceId);

    ResumeBillingContext rearmBillingForResume(
            Long taskId,
            Long userId,
            BigDecimal frozenAmount,
            String billingSnapshotJson,
            String expectedTerminalStatus,
            ResumeTaskMutation taskMutation,
            String dispatchMode);

    boolean requestResumeBillingRollback(Long taskId, Long userId, ResumeBillingContext context);

    ResumeBillingContext markResumeBillingDispatchIntent(Long taskId, ResumeBillingContext context);

    void confirmResumeBillingSubmission(Long taskId, ResumeBillingContext context);

    void confirmResumeBillingSubmission(Long taskId, String dispatchToken);

    boolean rollbackResumeBilling(Long taskId, Long userId, ResumeBillingContext context);

    List<ResumeBillingRecovery> listStaleResumeBillingRecoveries(int batchSize);

    boolean recoverResumeBillingIfNeeded(Long taskId, Long userId);

    boolean hasActiveResumeBilling(Long taskId, String billingTraceId);

    boolean rollbackResumeAfterQueueFailure(Long taskId, Long userId);

    boolean rollbackDeadResumeExecution(Long taskId, Long userId, String dispatchToken);

    String resolveBillingSnapshotJson(Long taskId, String billingSnapshotJson);

    void restoreBillingSnapshotJson(Long taskId, String billingSnapshotJson, String billingSnapshotRefJson);

    int retryStaleFrozenBillings(int batchSize);

    int retryPartialExtraCharges(int batchSize);
}
