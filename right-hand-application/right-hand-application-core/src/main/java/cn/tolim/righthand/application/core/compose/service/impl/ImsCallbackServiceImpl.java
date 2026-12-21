package cn.tolim.righthand.application.core.compose.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.compose.config.MpsConfigManager;
import cn.tolim.righthand.application.core.compose.service.ImsCallbackService;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.impl.AliyunImsVideoProviderClient;
import cn.tolim.righthand.application.core.media.service.TaskCompletionService;
import cn.tolim.righthand.application.core.media.service.TaskDispatchService;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.net.URI;
import java.util.Date;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ImsCallbackServiceImpl implements ImsCallbackService {
    private final RightHandMediaTaskMapper taskMapper;
    private final AliyunImsVideoProviderClient providerClient;
    private final TaskCompletionService completionService;
    private final TaskDispatchService taskDispatchService;

    @Override
    public void handle(String jobId, String eventMessage, String userData) {
        try {
            String resolvedJobId = firstNotBlank(jobId, readJsonValue(eventMessage, "JobId", "jobId"));
            String callbackUserData = firstNotBlank(userData, readJsonValue(eventMessage, "UserData", "userData"));
            RightHandMediaTask task = null;
            if (StrUtil.isNotBlank(resolvedJobId)) {
                task = taskMapper
                        .selectList(Wrappers.<RightHandMediaTask>lambdaQuery()
                                .eq(RightHandMediaTask::getProtocol, MpsConfigManager.MODE_ALIYUN_IMS)
                                .eq(RightHandMediaTask::getProviderTaskId, resolvedJobId)
                                .last("LIMIT 1"))
                        .stream()
                        .findFirst()
                        .orElse(null);
            }
            if (task == null) {
                String taskId = firstNotBlank(
                        readJsonValue(callbackUserData, "TaskId", "taskId"),
                        readJsonValue(eventMessage, "TaskId", "taskId"));
                if (StrUtil.isNotBlank(taskId)) {
                    task = taskMapper.selectById(Long.valueOf(taskId));
                }
            }
            if (task == null) {
                log.warn(Messages.get(
                        "log.application_core.compose.service.impl.ims_callback_service_impl.1", resolvedJobId));
                return;
            }
            if (!MpsConfigManager.MODE_ALIYUN_IMS.equals(task.getProtocol())) {
                log.warn(Messages.get(
                        "log.application_core.compose.service.impl.ims_callback_service_impl.2",
                        task.getId(),
                        task.getProtocol()));
                return;
            }
            ProviderTaskResult result = null;
            if (StrUtil.isBlank(task.getProviderTaskId())) {
                result = providerClient.query(null, resolvedJobId);
                if (!isSafeRecoveredProviderTask(task, resolvedJobId, callbackUserData, result)
                        || !bindRecoveredProviderTask(task, resolvedJobId, callbackUserData)) {
                    log.warn(Messages.get(
                            "log.application_core.compose.service.impl.ims_callback_service_impl.3",
                            task.getId(),
                            resolvedJobId));
                    return;
                }
            }
            if (result == null) {
                result = providerClient.query(null, task.getProviderTaskId());
            }
            if (Boolean.TRUE.equals(result.getQuerySuccessful())
                    && Boolean.TRUE.equals(result.getTerminalConfirmed())) {
                completionService.completeTask(task.getId(), result);
                return;
            }
            taskMapper.update(
                    null,
                    Wrappers.<RightHandMediaTask>lambdaUpdate()
                            .eq(RightHandMediaTask::getId, task.getId())
                            .set(RightHandMediaTask::getNextPollTime, new Date())
                            .set(RightHandMediaTask::getUpdateTime, new Date()));
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.compose.service.impl.ims_callback_service_impl.4", e.getMessage()));
        }
    }

    private boolean isSafeRecoveredProviderTask(
            RightHandMediaTask task, String jobId, String userData, ProviderTaskResult result) {
        String callbackTaskId = readJsonValue(userData, "TaskId", "taskId");
        if (!MediaTaskStatus.PENDING.name().equals(task.getStatus())
                || StrUtil.isBlank(jobId)
                || !String.valueOf(task.getId()).equals(callbackTaskId)) {
            return false;
        }
        if (result == null
                || !Boolean.TRUE.equals(result.getQuerySuccessful())
                || !Boolean.TRUE.equals(result.getTerminalConfirmed())
                || !(MediaTaskStatus.SUCCEEDED.name().equals(result.getStatus())
                        || MediaTaskStatus.FAILED.name().equals(result.getStatus()))) {
            return false;
        }
        String officialTaskId = readOfficialUserDataTaskId(result.getRawResponse());
        if (!String.valueOf(task.getId()).equals(officialTaskId)) {
            return false;
        }
        if (MediaTaskStatus.FAILED.name().equals(result.getStatus())) {
            return true;
        }
        if (StrUtil.isBlank(result.getResultUrl())) {
            return false;
        }
        String expectedObjectPath = readExpectedOutputObjectPath(task.getRequestJson());
        try {
            return StrUtil.isNotBlank(expectedObjectPath)
                    && normalizeObjectPath(expectedObjectPath)
                            .equals(normalizeObjectPath(
                                    URI.create(result.getResultUrl()).getPath()));
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.compose.service.impl.ims_callback_service_impl.5", task.getId(), jobId));
            return false;
        }
    }

    private String readOfficialUserDataTaskId(String rawResponse) {
        if (StrUtil.isBlank(rawResponse)) {
            return null;
        }
        try {
            JSONObject response = JSON.parseObject(rawResponse);
            JSONObject job = response.getJSONObject("MediaProducingJob");
            if (job == null) {
                job = response.getJSONObject("mediaProducingJob");
            }
            String officialUserData =
                    job == null ? null : firstNotBlank(job.getString("UserData"), job.getString("userData"));
            return readJsonValue(officialUserData, "TaskId", "taskId");
        } catch (Exception e) {
            return null;
        }
    }

    private boolean bindRecoveredProviderTask(RightHandMediaTask task, String jobId, String userData) {
        String callbackTaskId = readJsonValue(userData, "TaskId", "taskId");
        if (!MediaTaskStatus.PENDING.name().equals(task.getStatus())
                || StrUtil.isBlank(jobId)
                || !String.valueOf(task.getId()).equals(callbackTaskId)) {
            return false;
        }
        task.setProviderTaskId(jobId);
        taskDispatchService.initComposeDispatchSchedule(task);
        int updated = taskMapper.update(
                null,
                Wrappers.<RightHandMediaTask>lambdaUpdate()
                        .eq(RightHandMediaTask::getId, task.getId())
                        .eq(RightHandMediaTask::getStatus, MediaTaskStatus.PENDING.name())
                        .and(w -> w.isNull(RightHandMediaTask::getProviderTaskId)
                                .or()
                                .eq(RightHandMediaTask::getProviderTaskId, ""))
                        .set(RightHandMediaTask::getProviderTaskId, jobId)
                        .set(RightHandMediaTask::getStatus, task.getStatus())
                        .set(RightHandMediaTask::getDispatchMode, task.getDispatchMode())
                        .set(RightHandMediaTask::getScheduleSnapshotJson, task.getScheduleSnapshotJson())
                        .set(RightHandMediaTask::getUpstreamAcceptTime, task.getUpstreamAcceptTime())
                        .set(RightHandMediaTask::getLastProgressTime, task.getLastProgressTime())
                        .set(RightHandMediaTask::getCallbackDeadline, task.getCallbackDeadline())
                        .set(RightHandMediaTask::getNextPollTime, task.getNextPollTime())
                        .set(RightHandMediaTask::getUpdateTime, new Date()));
        if (updated == 1) {
            log.info(Messages.get(
                    "log.application_core.compose.service.impl.ims_callback_service_impl.6", task.getId(), jobId));
            return true;
        }
        return false;
    }

    private String readJsonValue(String raw, String... keys) {
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        try {
            JSONObject object = JSON.parseObject(raw);
            for (String key : keys) {
                String value = object.getString(key);
                if (StrUtil.isNotBlank(value)) {
                    return value;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private String readExpectedOutputObjectPath(String requestJson) {
        if (StrUtil.isBlank(requestJson)) {
            return null;
        }
        try {
            JSONObject request = JSON.parseObject(requestJson);
            JSONObject plan = request == null ? null : request.getJSONObject("composePlan");
            return plan == null ? null : plan.getString("outputObjectPath");
        } catch (Exception e) {
            return null;
        }
    }

    private String normalizeObjectPath(String value) {
        String path = StrUtil.blankToDefault(value, "").trim();
        return path.startsWith("/") ? path : "/" + path;
    }

    private String firstNotBlank(String first, String second) {
        return StrUtil.isNotBlank(first) ? first : second;
    }
}
