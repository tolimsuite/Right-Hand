package cn.tolim.righthand.application.core.compose.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.compose.ComposeConstants;
import cn.tolim.righthand.application.core.compose.domain.ComposeBillingSnapshot;
import cn.tolim.righthand.application.core.compose.service.ComposeBatchSlotCoordinator;
import cn.tolim.righthand.application.core.compose.service.ComposeBillingService;
import cn.tolim.righthand.application.core.compose.service.ComposeCompletionService;
import cn.tolim.righthand.application.core.media.enums.MediaBillingStatus;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.platform.domain.RightHandEpisodeEditor;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandEpisodeEditorMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import java.math.BigDecimal;
import java.util.Date;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ComposeCompletionServiceImpl implements ComposeCompletionService {

    private static final int MAX_RUNNING_PROGRESS = 99;

    private final RightHandMediaTaskMapper rightHandMediaTaskMapper;

    private final RightHandEpisodeEditorMapper rightHandEpisodeEditorMapper;

    private final ComposeBillingService composeBillingService;

    private final ComposeBatchSlotCoordinator composeBatchSlotCoordinator;

    @jakarta.annotation.Resource
    private cn.tolim.righthand.application.core.billing.service.BillingFacadeService runtimeBilling;

    @Override
    public void onSucceeded(RightHandMediaTask task, ProviderTaskResult result) {
        if (cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext.isBudgetManagedBizTaskType(
                task.getBizTaskType())) {
            var snapshot = JSON.parseObject(
                    task.getBillingSnapshotJson(),
                    cn.tolim.righthand.application.core.billing.model.BillingSnapshot.class);
            long seconds =
                    result != null && result.getOutputDurationSeconds() != null && result.getOutputDurationSeconds() > 0
                            ? result.getOutputDurationSeconds()
                            : Objects.requireNonNullElse(snapshot.getExpectedDurationSeconds(), 0);
            task.setOutputDurationSeconds(seconds);
            if (!runtimeBilling.settleBilling(
                    task, seconds > 0 ? java.util.Map.of("actualDuration", seconds) : java.util.Map.of())) {
                throw new cn.tolim.righthand.support.exception.ServiceException(
                        Messages.get("error.application_core.compose.service.impl.compose_completion_service_impl.1"));
            }
            persistRuntimeBilling(task);
            return;
        }
        ComposeBillingSnapshot snapshot = parseSnapshot(task);
        long actualSeconds = resolveActualSeconds(result, snapshot);
        if (Objects.nonNull(snapshot)) {
            composeBillingService.settle(task.getUserId(), actualSeconds, snapshot, task.getBillingTraceId());
        } else {
            log.warn(Messages.get(
                    "log.application_core.compose.service.impl.compose_completion_service_impl.1", task.getId()));
        }
        LambdaUpdateWrapper<RightHandMediaTask> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandMediaTask::getId, task.getId());
        update.set(RightHandMediaTask::getOutputDurationSeconds, actualSeconds);
        update.set(RightHandMediaTask::getBillingStatus, MediaBillingStatus.SUCCESS.name());
        update.set(RightHandMediaTask::getFrozenAmount, BigDecimal.ZERO);
        update.set(RightHandMediaTask::getUpdateTime, new Date());
        rightHandMediaTaskMapper.update(null, update);
        if (ComposeConstants.CALLBACK_EPISODE_EDITOR.equalsIgnoreCase(task.getCallbackCategory())
                && Objects.nonNull(task.getCallbackRecordId())) {
            composeBatchSlotCoordinator.releaseExport(task.getCallbackRecordId(), String.valueOf(task.getId()));
        } else if (StrUtil.isNotBlank(task.getComposeBatchId())) {
            composeBatchSlotCoordinator.releaseVoiceover(task.getComposeBatchId());
        }
        log.info(Messages.get(
                "log.application_core.compose.service.impl.compose_completion_service_impl.2",
                task.getId(),
                actualSeconds));
    }

    @Override
    public void onFailed(RightHandMediaTask task, ProviderTaskResult result) {
        if (cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext.isBudgetManagedBizTaskType(
                task.getBizTaskType())) {
            if (!runtimeBilling.refundBilling(task)) {
                throw new cn.tolim.righthand.support.exception.ServiceException(
                        Messages.get("error.application_core.compose.service.impl.compose_completion_service_impl.2"));
            }
            persistRuntimeBilling(task);
            return;
        }
        ComposeBillingSnapshot snapshot = parseSnapshot(task);
        if (Objects.nonNull(snapshot)) {
            composeBillingService.refund(task.getUserId(), snapshot, task.getBillingTraceId());
        } else {
            log.warn(Messages.get(
                    "log.application_core.compose.service.impl.compose_completion_service_impl.3", task.getId()));
        }
        LambdaUpdateWrapper<RightHandMediaTask> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandMediaTask::getId, task.getId());
        update.set(RightHandMediaTask::getBillingStatus, MediaBillingStatus.FAILED.name());
        update.set(RightHandMediaTask::getFrozenAmount, BigDecimal.ZERO);
        update.set(RightHandMediaTask::getUpdateTime, new Date());
        rightHandMediaTaskMapper.update(null, update);
        if (ComposeConstants.CALLBACK_EPISODE_EDITOR.equalsIgnoreCase(task.getCallbackCategory())
                && Objects.nonNull(task.getCallbackRecordId())) {
            writeEpisodeEditorFailed(task, result);
            composeBatchSlotCoordinator.releaseExport(task.getCallbackRecordId(), String.valueOf(task.getId()));
        } else if (StrUtil.isNotBlank(task.getComposeBatchId())) {
            composeBatchSlotCoordinator.releaseVoiceover(task.getComposeBatchId());
        }
        log.info(Messages.get(
                "log.application_core.compose.service.impl.compose_completion_service_impl.4", task.getId()));
    }

    private void persistRuntimeBilling(RightHandMediaTask task) {
        LambdaUpdateWrapper<RightHandMediaTask> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandMediaTask::getId, task.getId());
        update.set(RightHandMediaTask::getBillingStatus, task.getBillingStatus());
        update.set(RightHandMediaTask::getActualCost, task.getActualCost());
        update.set(RightHandMediaTask::getFrozenAmount, task.getFrozenAmount());
        update.set(RightHandMediaTask::getBillingSnapshotJson, task.getBillingSnapshotJson());
        if (task.getOutputDurationSeconds() != null)
            update.set(RightHandMediaTask::getOutputDurationSeconds, task.getOutputDurationSeconds());
        update.set(RightHandMediaTask::getUpdateTime, new Date());
        if (rightHandMediaTaskMapper.update(null, update) != 1)
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.compose.service.impl.compose_completion_service_impl.3"));
    }

    @Override
    public void onProgress(RightHandMediaTask task, Integer progress) {
        if (Objects.isNull(progress)
                || !ComposeConstants.CALLBACK_EPISODE_EDITOR.equalsIgnoreCase(task.getCallbackCategory())
                || Objects.isNull(task.getCallbackRecordId())) {
            return;
        }
        int clamped = Math.max(0, Math.min(MAX_RUNNING_PROGRESS, progress));
        try {
            LambdaUpdateWrapper<RightHandEpisodeEditor> update = new LambdaUpdateWrapper<>();
            update.eq(RightHandEpisodeEditor::getId, task.getCallbackRecordId());
            update.eq(RightHandEpisodeEditor::getExportTaskId, String.valueOf(task.getId()));
            update.eq(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_COMPOSING);
            update.and(w -> w.isNull(RightHandEpisodeEditor::getExportProgress)
                    .or()
                    .lt(RightHandEpisodeEditor::getExportProgress, clamped));
            update.set(RightHandEpisodeEditor::getExportProgress, clamped);
            update.set(RightHandEpisodeEditor::getUpdateTime, new Date());
            rightHandEpisodeEditorMapper.update(null, update);
        } catch (Exception ex) {
            log.warn(
                    Messages.get(
                            "log.application_core.compose.service.impl.compose_completion_service_impl.5",
                            task.getId(),
                            task.getCallbackRecordId(),
                            progress),
                    ex);
        }
    }

    private void writeEpisodeEditorFailed(RightHandMediaTask task, ProviderTaskResult result) {
        String errorMsg = Objects.nonNull(result) && StrUtil.isNotBlank(result.getErrorMessage())
                ? result.getErrorMessage()
                : "合成失败";
        LambdaUpdateWrapper<RightHandEpisodeEditor> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandEpisodeEditor::getId, task.getCallbackRecordId());
        update.eq(RightHandEpisodeEditor::getExportTaskId, String.valueOf(task.getId()));
        update.eq(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_COMPOSING);
        update.set(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_FAILED);
        update.set(RightHandEpisodeEditor::getErrorMsg, errorMsg);
        update.set(RightHandEpisodeEditor::getUpdateTime, new Date());
        rightHandEpisodeEditorMapper.update(null, update);
    }

    private ComposeBillingSnapshot parseSnapshot(RightHandMediaTask task) {
        if (StrUtil.isBlank(task.getBillingSnapshotJson())) {
            return null;
        }
        try {
            return JSON.parseObject(task.getBillingSnapshotJson(), ComposeBillingSnapshot.class);
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.compose.service.impl.compose_completion_service_impl.6",
                            task.getId()),
                    e);
            return null;
        }
    }

    private long resolveActualSeconds(ProviderTaskResult result, ComposeBillingSnapshot snapshot) {
        if (Objects.nonNull(result)
                && Objects.nonNull(result.getOutputDurationSeconds())
                && result.getOutputDurationSeconds() > 0) {
            return result.getOutputDurationSeconds();
        }
        return Objects.nonNull(snapshot) ? snapshot.getEstimatedSeconds() : 0L;
    }
}
