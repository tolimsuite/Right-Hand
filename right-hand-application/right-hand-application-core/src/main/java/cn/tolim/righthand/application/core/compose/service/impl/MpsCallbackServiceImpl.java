package cn.tolim.righthand.application.core.compose.service.impl;

import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.compose.ComposeConstants;
import cn.tolim.righthand.application.core.compose.service.ComposeCompletionService;
import cn.tolim.righthand.application.core.compose.service.MpsCallbackService;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.impl.MpsVideoProviderClient;
import cn.tolim.righthand.application.core.media.service.TaskCompletionService;
import cn.tolim.righthand.application.core.media.service.TaskDispatchService;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import java.net.URI;
import java.util.Date;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class MpsCallbackServiceImpl implements MpsCallbackService {

    private static final String NONCE_CACHE_PREFIX = "mps:callback:nonce:";

    private static final int NONCE_TTL_MINUTES = 30;

    private final RightHandMediaTaskMapper rightHandMediaTaskMapper;

    private final TaskCompletionService taskCompletionService;

    private final MpsVideoProviderClient mpsVideoProviderClient;

    private final ComposeCompletionService composeCompletionService;

    private final TaskDispatchService taskDispatchService;

    private final RedisCache redisCache;

    @Override
    public void handleMpsCallback(String rawBody) {
        try {
            JSONObject root = parse(rawBody);
            if (root == null) {
                log.warn(Messages.get("log.application_core.compose.service.impl.mps_callback_service_impl.1"));
                return;
            }
            String providerTaskId = resolveProviderTaskId(root);
            String sessionContext = resolveSessionContext(root);
            String sessionId = resolveSessionId(root);
            if (StrUtil.isBlank(providerTaskId) && StrUtil.isBlank(sessionContext)) {
                log.warn(Messages.get("log.application_core.compose.service.impl.mps_callback_service_impl.2"));
                return;
            }

            RightHandMediaTask task = findActiveComposeTask(providerTaskId, sessionContext);
            if (task == null) {
                log.info(Messages.get(
                        "log.application_core.compose.service.impl.mps_callback_service_impl.3",
                        providerTaskId,
                        sessionContext));
                return;
            }

            if (!verifyConsistency(task, providerTaskId, sessionContext)) {
                log.warn(Messages.get(
                        "log.application_core.compose.service.impl.mps_callback_service_impl.4",
                        task.getId(),
                        providerTaskId,
                        sessionContext));
                return;
            }

            ProviderTaskResult taskResult = null;
            if (StrUtil.isBlank(task.getProviderTaskId())) {
                taskResult = mpsVideoProviderClient.query(null, providerTaskId);
                if (!isSafeRecoveredProviderTask(task, providerTaskId, sessionId, sessionContext, taskResult)
                        || !bindRecoveredProviderTask(task, providerTaskId, sessionId, sessionContext)) {
                    log.warn(Messages.get(
                            "log.application_core.compose.service.impl.mps_callback_service_impl.5",
                            task.getId(),
                            providerTaskId));
                    return;
                }
            }

            if (taskResult == null) {
                taskResult = mpsVideoProviderClient.query(null, task.getProviderTaskId());
            }
            if (taskResult == null
                    || (!MediaTaskStatus.SUCCEEDED.name().equals(taskResult.getStatus())
                            && !MediaTaskStatus.FAILED.name().equals(taskResult.getStatus()))) {
                if (taskResult != null
                        && Boolean.TRUE.equals(taskResult.getQuerySuccessful())
                        && MediaTaskStatus.PROCESSING.name().equals(taskResult.getStatus())) {
                    taskDispatchService.markUpstreamProgress(task);
                    composeCompletionService.onProgress(task, taskResult.getProgress());
                }
                log.info(Messages.get(
                        "log.application_core.compose.service.impl.mps_callback_service_impl.6",
                        task.getId(),
                        taskResult == null ? null : taskResult.getStatus(),
                        taskResult == null ? null : taskResult.getProgress()));
                return;
            }

            String replayKey = StrUtil.isNotBlank(providerTaskId) ? providerTaskId : String.valueOf(task.getId());
            if (!checkAndStoreNonce(replayKey)) {
                log.info(Messages.get(
                        "log.application_core.compose.service.impl.mps_callback_service_impl.7",
                        task.getId(),
                        replayKey));
                return;
            }

            taskCompletionService.completeTask(task.getId(), taskResult);
            log.info(Messages.get(
                    "log.application_core.compose.service.impl.mps_callback_service_impl.8",
                    task.getId(),
                    taskResult.getStatus()));
        } catch (Exception ex) {
            log.error(Messages.get("log.application_core.compose.service.impl.mps_callback_service_impl.9"), ex);
        }
    }

    private boolean isSafeRecoveredProviderTask(
            RightHandMediaTask task,
            String providerTaskId,
            String sessionId,
            String sessionContext,
            ProviderTaskResult result) {
        String expectedTaskId = String.valueOf(task.getId());
        if (!MediaTaskStatus.PENDING.name().equals(task.getStatus())
                || StrUtil.isBlank(providerTaskId)
                || !expectedTaskId.equals(sessionContext)
                || !("compose_" + expectedTaskId).equals(sessionId)
                || result == null
                || !Boolean.TRUE.equals(result.getQuerySuccessful())
                || !Boolean.TRUE.equals(result.getTerminalConfirmed())
                || !(MediaTaskStatus.SUCCEEDED.name().equals(result.getStatus())
                        || MediaTaskStatus.FAILED.name().equals(result.getStatus()))) {
            return false;
        }
        String expectedPath = readExpectedOutputObjectPath(task.getRequestJson());
        try {
            String actualPath = MediaTaskStatus.SUCCEEDED.name().equals(result.getStatus())
                    ? URI.create(result.getResultUrl()).getPath()
                    : readOfficialOutputPath(result.getRawResponse());
            return outputPathMatches(expectedPath, actualPath);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.compose.service.impl.mps_callback_service_impl.10",
                    task.getId(),
                    providerTaskId));
            return false;
        }
    }

    private String readOfficialOutputPath(String rawResponse) {
        JSONObject root = parse(rawResponse);
        JSONObject response = root == null ? null : root.getJSONObject("Response");
        JSONObject editTask = response == null ? null : response.getJSONObject("EditMediaTask");
        JSONObject output = editTask == null ? null : editTask.getJSONObject("Output");
        if (output == null) {
            return null;
        }
        return StrUtil.blankToDefault(output.getString("Path"), output.getString("OutputObjectPath"));
    }

    private String readExpectedOutputObjectPath(String requestJson) {
        JSONObject root = parse(requestJson);
        if (root == null) {
            return null;
        }
        JSONObject request = root.getJSONObject("editMediaRequest");
        return (request == null ? root : request).getString("OutputObjectPath");
    }

    private boolean outputPathMatches(String expected, String actual) {
        if (StrUtil.isBlank(expected) || StrUtil.isBlank(actual)) {
            return false;
        }
        if (expected.equals(actual)) {
            return true;
        }
        String marker = ".{format}";
        if (!expected.endsWith(marker)) {
            return false;
        }
        String prefix = expected.substring(0, expected.length() - marker.length());
        if (!actual.startsWith(prefix + ".")) {
            return false;
        }
        return actual.substring(prefix.length() + 1).matches("[A-Za-z0-9]{1,10}");
    }

    private RightHandMediaTask findActiveComposeTask(String providerTaskId, String sessionContext) {
        if (StrUtil.isNotBlank(providerTaskId)) {
            LambdaQueryWrapper<RightHandMediaTask> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(RightHandMediaTask::getProviderTaskId, providerTaskId);
            wrapper.eq(RightHandMediaTask::getMediaType, ComposeConstants.MEDIA_TYPE_COMPOSE);
            wrapper.in(
                    RightHandMediaTask::getStatus,
                    MediaTaskStatus.WAIT_CALLBACK.name(),
                    MediaTaskStatus.WAIT_POLL.name(),
                    MediaTaskStatus.PROCESSING.name(),
                    MediaTaskStatus.PENDING.name());
            wrapper.last("LIMIT 1");
            RightHandMediaTask task = rightHandMediaTaskMapper.selectList(wrapper).stream()
                    .findFirst()
                    .orElse(null);
            if (task != null) {
                return task;
            }
        }
        if (StrUtil.isNotBlank(sessionContext) && NumberUtil.isLong(sessionContext)) {
            RightHandMediaTask task = rightHandMediaTaskMapper.selectById(Long.parseLong(sessionContext));
            if (task != null
                    && ComposeConstants.MEDIA_TYPE_COMPOSE.equals(task.getMediaType())
                    && isActive(task.getStatus())) {
                return task;
            }
        }
        return null;
    }

    private boolean bindRecoveredProviderTask(
            RightHandMediaTask task, String providerTaskId, String sessionId, String sessionContext) {
        String expectedTaskId = String.valueOf(task.getId());
        if (!MediaTaskStatus.PENDING.name().equals(task.getStatus())
                || StrUtil.isBlank(providerTaskId)
                || !expectedTaskId.equals(sessionContext)
                || !("compose_" + expectedTaskId).equals(sessionId)) {
            return false;
        }
        task.setProviderTaskId(providerTaskId);
        taskDispatchService.initComposeDispatchSchedule(task);
        Date now = new Date();
        LambdaUpdateWrapper<RightHandMediaTask> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandMediaTask::getId, task.getId());
        update.eq(RightHandMediaTask::getStatus, MediaTaskStatus.PENDING.name());
        update.and(w ->
                w.isNull(RightHandMediaTask::getProviderTaskId).or().eq(RightHandMediaTask::getProviderTaskId, ""));
        update.set(RightHandMediaTask::getProviderTaskId, providerTaskId);
        update.set(RightHandMediaTask::getStatus, task.getStatus());
        update.set(RightHandMediaTask::getDispatchMode, task.getDispatchMode());
        update.set(RightHandMediaTask::getScheduleSnapshotJson, task.getScheduleSnapshotJson());
        update.set(RightHandMediaTask::getUpstreamAcceptTime, task.getUpstreamAcceptTime());
        update.set(RightHandMediaTask::getLastProgressTime, task.getLastProgressTime());
        update.set(RightHandMediaTask::getCallbackDeadline, task.getCallbackDeadline());
        update.set(RightHandMediaTask::getNextPollTime, task.getNextPollTime());
        update.set(RightHandMediaTask::getUpdateTime, now);
        boolean bound = rightHandMediaTaskMapper.update(null, update) == 1;
        if (bound) {
            log.info(Messages.get(
                    "log.application_core.compose.service.impl.mps_callback_service_impl.11",
                    task.getId(),
                    providerTaskId));
        }
        return bound;
    }

    private boolean verifyConsistency(RightHandMediaTask task, String providerTaskId, String sessionContext) {
        if (StrUtil.isNotBlank(providerTaskId)
                && StrUtil.isNotBlank(task.getProviderTaskId())
                && !providerTaskId.equals(task.getProviderTaskId())) {
            return false;
        }
        return !StrUtil.isNotBlank(sessionContext) || sessionContext.equals(String.valueOf(task.getId()));
    }

    private boolean isActive(String status) {
        return MediaTaskStatus.WAIT_CALLBACK.name().equals(status)
                || MediaTaskStatus.WAIT_POLL.name().equals(status)
                || MediaTaskStatus.PROCESSING.name().equals(status)
                || MediaTaskStatus.PENDING.name().equals(status);
    }

    private String resolveProviderTaskId(JSONObject root) {
        String taskId = root.getString("TaskId");
        if (StrUtil.isNotBlank(taskId)) {
            return taskId;
        }
        for (String eventKey : new String[] {"EditMediaTaskEvent", "EditMediaTask", "WorkflowTaskEvent"}) {
            JSONObject event = root.getJSONObject(eventKey);
            if (event != null && StrUtil.isNotBlank(event.getString("TaskId"))) {
                return event.getString("TaskId");
            }
        }
        return null;
    }

    private String resolveSessionContext(JSONObject root) {
        String sessionContext = root.getString("SessionContext");
        if (StrUtil.isNotBlank(sessionContext)) {
            return sessionContext;
        }
        for (String eventKey : new String[] {"EditMediaTaskEvent", "EditMediaTask", "WorkflowTaskEvent"}) {
            JSONObject event = root.getJSONObject(eventKey);
            if (event != null && StrUtil.isNotBlank(event.getString("SessionContext"))) {
                return event.getString("SessionContext");
            }
        }
        return null;
    }

    private String resolveSessionId(JSONObject root) {
        String sessionId = root.getString("SessionId");
        if (StrUtil.isNotBlank(sessionId)) {
            return sessionId;
        }
        for (String eventKey : new String[] {"EditMediaTaskEvent", "EditMediaTask", "WorkflowTaskEvent"}) {
            JSONObject event = root.getJSONObject(eventKey);
            if (event != null && StrUtil.isNotBlank(event.getString("SessionId"))) {
                return event.getString("SessionId");
            }
        }
        return null;
    }

    private boolean checkAndStoreNonce(String nonce) {
        if (StrUtil.isBlank(nonce)) {
            return true;
        }
        String key = NONCE_CACHE_PREFIX + nonce;
        try {
            if (Boolean.TRUE.equals(redisCache.hasKey(key))) {
                return false;
            }
            redisCache.setCacheObject(key, "1", NONCE_TTL_MINUTES, TimeUnit.MINUTES);
            return true;
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.compose.service.impl.mps_callback_service_impl.12", ex.getMessage()));
            return true;
        }
    }

    private JSONObject parse(String raw) {
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        try {
            return JSON.parseObject(raw);
        } catch (Exception e) {
            return null;
        }
    }
}
