package cn.tolim.righthand.application.core.media.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.billing.util.ResolutionUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.heart.HeartTaskStateService;
import cn.tolim.righthand.application.core.media.constants.KlingConstants;
import cn.tolim.righthand.application.core.media.constants.MinimaxH3Constants;
import cn.tolim.righthand.application.core.media.constants.ViduConstants;
import cn.tolim.righthand.application.core.media.enums.DispatchMode;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.enums.MediaType;
import cn.tolim.righthand.application.core.media.event.MediaTaskProgressEvent;
import cn.tolim.righthand.application.core.media.model.ScheduleStrategy;
import cn.tolim.righthand.application.core.media.model.TaskRecheckResult;
import cn.tolim.righthand.application.core.media.provider.ImageProviderClient;
import cn.tolim.righthand.application.core.media.provider.KlingCallbackSupport;
import cn.tolim.righthand.application.core.media.provider.MinimaxH3CallbackSupport;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.TextProviderClient;
import cn.tolim.righthand.application.core.media.provider.VideoProviderClient;
import cn.tolim.righthand.application.core.media.provider.ViduCallbackSupport;
import cn.tolim.righthand.application.core.media.reconciliation.AuthoritativeProviderTaskQuery;
import cn.tolim.righthand.application.core.media.service.MediaTaskAnomalyRegistry;
import cn.tolim.righthand.application.core.media.service.TaskCompletionService;
import cn.tolim.righthand.application.core.media.service.TaskDispatchService;
import cn.tolim.righthand.application.core.media.util.MediaTaskPayloadSanitizer;
import cn.tolim.righthand.application.core.media.util.TaskLivenessDecider;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.domain.model.ModelInvocationModes;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class TaskDispatchServiceImpl implements TaskDispatchService {

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private MediaTaskAnomalyRegistry anomalyRegistry;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelTaskConfigurationResolver
            taskConfigurationResolver;

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.beans.factory.ObjectProvider<
                    cn.tolim.righthand.application.core.media.reconciliation.MediaSubmissionReconciliationService>
            submissionReconciliations;

    @org.springframework.beans.factory.annotation.Autowired
    private org.redisson.api.RedissonClient queryLocks;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.media.service.MediaTaskQueryTracker queryTracker;

    @org.springframework.beans.factory.annotation.Autowired
    private HeartTaskStateService heartTaskStateService;

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.context.ApplicationEventPublisher eventPublisher;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.media.service.MediaExecutionPermitService executionPermits;

    private static final Logger UPSTREAM_ANOMALY_LOG = LoggerFactory.getLogger("media-upstream-anomaly");

    private static final int LIVENESS_RECONCILE_MIN_INTERVAL_SECONDS = 60;

    private final RightHandMediaTaskMapper rightHandMediaTaskMapper;
    private final IAiModelConfigService aiModelConfigService;
    private final TaskCompletionService taskCompletionService;
    private final List<ImageProviderClient> imageProviderClients;
    private final List<VideoProviderClient> videoProviderClients;
    private final List<TextProviderClient> textProviderClients;
    private final List<cn.tolim.righthand.application.core.media.provider.AudioProviderClient> audioProviderClients;

    private final cn.tolim.righthand.application.core.rps.queue.MediaGenFanInSupport mediaGenFanInSupport;

    private final cn.tolim.righthand.application.core.compose.service.ComposeCompletionService composeCompletionService;

    public TaskDispatchServiceImpl(
            RightHandMediaTaskMapper rightHandMediaTaskMapper,
            IAiModelConfigService aiModelConfigService,
            TaskCompletionService taskCompletionService,
            List<ImageProviderClient> imageProviderClients,
            List<VideoProviderClient> videoProviderClients,
            List<TextProviderClient> textProviderClients,
            List<cn.tolim.righthand.application.core.media.provider.AudioProviderClient> audioProviderClients,
            cn.tolim.righthand.application.core.rps.queue.MediaGenFanInSupport mediaGenFanInSupport,
            cn.tolim.righthand.application.core.compose.service.ComposeCompletionService composeCompletionService) {
        this.rightHandMediaTaskMapper = rightHandMediaTaskMapper;
        this.aiModelConfigService = aiModelConfigService;
        this.taskCompletionService = taskCompletionService;
        this.imageProviderClients = imageProviderClients;
        this.videoProviderClients = videoProviderClients;
        this.textProviderClients = textProviderClients;
        this.audioProviderClients = audioProviderClients;
        this.mediaGenFanInSupport = mediaGenFanInSupport;
        this.composeCompletionService = composeCompletionService;
    }

    @Override
    public void initDispatchSchedule(RightHandMediaTask task, AiModelConfigVo modelConfig) {
        ScheduleStrategy strategy = resolveStrategy(task, modelConfig);
        applyLivenessDefaults(strategy, task);
        applyVideoScaledMaxLife(strategy, task);

        String dispatchMode;
        if (Objects.equals(task.getMediaType(), MediaType.TEXT.name())) {
            dispatchMode = DispatchMode.DIRECT.name();
        } else if (Boolean.TRUE.equals(strategy.getSupportsCallback())
                && hasUsableCallbackConfiguration(modelConfig)
                && DispatchMode.CALLBACK_FIRST.name().equals(strategy.getDispatchMode())) {
            dispatchMode = DispatchMode.CALLBACK_FIRST.name();
        } else {
            dispatchMode = DispatchMode.POLL_ONLY.name();
        }

        String snapshotJson = JSONUtil.toJsonStr(strategy);
        task.setDispatchMode(dispatchMode);
        task.setScheduleSnapshotJson(snapshotJson);

        Date now = new Date();
        task.setUpstreamAcceptTime(now);
        task.setLastProgressTime(now);
        if (DispatchMode.CALLBACK_FIRST.name().equals(dispatchMode)) {
            long deadlineMs = now.getTime() + (long) strategy.getFirstPollDelaySeconds() * 1000L;
            task.setCallbackDeadline(new Date(deadlineMs));
            task.setStatus(MediaTaskStatus.WAIT_CALLBACK.name());
            task.setNextPollTime(new Date(deadlineMs));
        } else if (DispatchMode.POLL_ONLY.name().equals(dispatchMode)) {
            long firstPollMs = now.getTime() + (long) strategy.getFirstPollDelaySeconds() * 1000L;
            task.setNextPollTime(new Date(firstPollMs));
            task.setStatus(MediaTaskStatus.WAIT_POLL.name());
        }
    }

    @Override
    public void initHeartAsyncSchedule(RightHandMediaTask task) {
        ScheduleStrategy strategy = new ScheduleStrategy();
        strategy.setDispatchMode(DispatchMode.HEART_ASYNC.name());
        strategy.setSupportsCallback(Boolean.FALSE);
        strategy.setFirstPollDelaySeconds(1);
        strategy.setBaseIntervalSeconds(2);
        strategy.setMaxIntervalSeconds(5);
        strategy.setBackoffFactor(1.0);
        strategy.setMaxRetryCount(1800);
        strategy.setMaxConsecutiveQueryFailures(6);
        strategy.setMaxLifeSeconds(3600);
        strategy.setProgressTimeoutSeconds(900);
        task.setDispatchMode(DispatchMode.HEART_ASYNC.name());
        task.setScheduleSnapshotJson(JSONUtil.toJsonStr(strategy));
        Date now = new Date();
        task.setUpstreamAcceptTime(now);
        task.setLastProgressTime(now);
        task.setNextPollTime(now);
        task.setRetryCount(0);
        task.setStatus(MediaTaskStatus.PENDING.name());
    }

    private void applyLivenessDefaults(ScheduleStrategy strategy, RightHandMediaTask task) {
        ScheduleStrategy defaults = defaultStrategyOf(task.getMediaType());
        if (strategy.getMaxLifeSeconds() <= 0) {
            strategy.setMaxLifeSeconds(defaults.getMaxLifeSeconds());
        }
        if (strategy.getProgressTimeoutSeconds() <= 0) {
            strategy.setProgressTimeoutSeconds(defaults.getProgressTimeoutSeconds());
        }
        if (Objects.isNull(strategy.getLifeSecondsPerVideoSecond())) {
            strategy.setLifeSecondsPerVideoSecond(defaults.getLifeSecondsPerVideoSecond());
        }
    }

    private ScheduleStrategy defaultStrategyOf(String mediaType) {
        if (Objects.equals(mediaType, MediaType.VIDEO.name())) {
            return ScheduleStrategy.defaultVideo();
        }
        if (Objects.equals(mediaType, MediaType.AUDIO.name())) {
            return ScheduleStrategy.defaultAudio();
        }
        return ScheduleStrategy.defaultImage();
    }

    private void applyVideoScaledMaxLife(ScheduleStrategy strategy, RightHandMediaTask task) {
        if (Objects.isNull(strategy)
                || Objects.isNull(task)
                || !Objects.equals(task.getMediaType(), MediaType.VIDEO.name())) {
            return;
        }
        Double perSecond = strategy.getLifeSecondsPerVideoSecond();
        if (Objects.isNull(perSecond) || perSecond <= 0 || StrUtil.isBlank(task.getRequestJson())) {
            return;
        }
        int durationSeconds;
        String resolution;
        try {
            JSONObject request = JSONUtil.parseObj(task.getRequestJson());
            durationSeconds = request.getInt("durationSeconds", 0);
            JSONObject options = request.getJSONObject("options");
            resolution = Objects.isNull(options) ? null : options.getStr("resolution");
        } catch (Exception ex) {
            log.debug(
                    Messages.get("log.application_core.media.service.impl.task_dispatch_service_impl.1", task.getId()));
            return;
        }
        if (durationSeconds <= 0) {
            return;
        }
        long scaled = Math.round(durationSeconds * perSecond * resolutionLifeFactor(resolution));
        int baseline = strategy.effectiveMaxLifeSeconds();
        if (scaled <= baseline) {
            return;
        }
        int scaledSeconds = (int) Math.min(scaled, Integer.MAX_VALUE);
        strategy.setMaxLifeSeconds(scaledSeconds);
        log.info(Messages.get(
                "log.application_core.media.service.impl.task_dispatch_service_impl.2",
                task.getId(),
                durationSeconds,
                resolution,
                baseline,
                scaledSeconds));
    }

    private double resolutionLifeFactor(String resolution) {
        String tier = StrUtil.trimToEmpty(ResolutionUtil.parseTier(resolution)).toLowerCase(Locale.ROOT);
        return switch (tier) {
            case "4k", "2160p" -> 3.0d;
            case "2k", "1440p" -> 2.4d;
            case "1080p" -> 1.8d;
            case "720p" -> 1.3d;
            default -> 1.0d;
        };
    }

    private boolean hasUsableCallbackConfiguration(AiModelConfigVo modelConfig) {
        if (Objects.isNull(modelConfig)) {
            return true;
        }
        String providerCode = StrUtil.trimToEmpty(modelConfig.getProviderCode()).toLowerCase(Locale.ROOT);
        if (MinimaxH3Constants.PROTOCOL_VIDEO.equalsIgnoreCase(StrUtil.trim(modelConfig.getProtocol()))) {
            boolean configured =
                    StrUtil.isNotBlank(MinimaxH3CallbackSupport.resolveCallbackUrlForSubmission(modelConfig));
            if (!configured) {
                log.info(Messages.get(
                        "log.application_core.media.service.impl.task_dispatch_service_impl.3",
                        modelConfig.getModelCode()));
            }
            return configured;
        }
        if (Objects.equals(KlingConstants.PROVIDER_CODE, providerCode)) {
            boolean configured = StrUtil.isNotBlank(KlingCallbackSupport.resolveCallbackUrlForSubmission(modelConfig));
            if (!configured) {
                log.info(Messages.get(
                        "log.application_core.media.service.impl.task_dispatch_service_impl.4",
                        modelConfig.getModelCode()));
            }
            return configured;
        }
        if (!Objects.equals(ViduConstants.PROVIDER_CODE, providerCode)) {
            return true;
        }
        boolean configured = StrUtil.isNotBlank(ViduCallbackSupport.resolveCallbackBaseUrl(modelConfig));
        if (!configured) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.task_dispatch_service_impl.5",
                    modelConfig.getModelCode()));
        }
        return configured;
    }

    @Override
    public void initComposeDispatchSchedule(RightHandMediaTask task) {
        ScheduleStrategy strategy = new ScheduleStrategy();
        strategy.setDispatchMode(DispatchMode.CALLBACK_FIRST.name());
        strategy.setSupportsCallback(Boolean.TRUE);
        strategy.setFirstPollDelaySeconds(60);
        strategy.setBaseIntervalSeconds(30);
        strategy.setMaxIntervalSeconds(120);
        strategy.setBackoffFactor(1.5);
        strategy.setMaxRetryCount(120);
        strategy.setMaxLifeSeconds(5400);
        strategy.setProgressTimeoutSeconds(900);

        task.setDispatchMode(DispatchMode.CALLBACK_FIRST.name());
        task.setScheduleSnapshotJson(JSONUtil.toJsonStr(strategy));
        Date acceptedAt = new Date();
        task.setUpstreamAcceptTime(acceptedAt);
        task.setLastProgressTime(acceptedAt);
        long deadlineMs = acceptedAt.getTime() + (long) strategy.getFirstPollDelaySeconds() * 1000L;
        task.setCallbackDeadline(new Date(deadlineMs));
        task.setNextPollTime(new Date(deadlineMs));
        task.setStatus(MediaTaskStatus.WAIT_CALLBACK.name());
    }

    @Override
    public int dispatchDueTasks(int batchSize) {
        LambdaQueryWrapper<RightHandMediaTask> wrapper = new LambdaQueryWrapper<>();
        wrapper.in(
                RightHandMediaTask::getStatus,
                MediaTaskStatus.WAIT_POLL.name(),
                MediaTaskStatus.PROCESSING.name(),
                MediaTaskStatus.PENDING.name(),
                MediaTaskStatus.RUNNING.name());
        wrapper.le(RightHandMediaTask::getNextPollTime, new Date());
        wrapper.isNotNull(RightHandMediaTask::getProviderTaskId);
        wrapper.ne(RightHandMediaTask::getProviderTaskId, "");
        wrapper.orderByAsc(RightHandMediaTask::getNextPollTime);
        wrapper.last("LIMIT " + batchSize);

        List<RightHandMediaTask> tasks = rightHandMediaTaskMapper.selectList(wrapper);
        if (tasks == null || tasks.isEmpty()) {
            return 0;
        }

        int dispatched = 0;
        for (RightHandMediaTask task : tasks) {
            try {
                dispatched += dispatchSingleTask(task) ? 1 : 0;
            } catch (Exception ex) {
                log.warn(Messages.get(
                        "log.application_core.media.service.impl.task_dispatch_service_impl.6",
                        task.getId(),
                        ex.getMessage()));
            }
        }
        return dispatched;
    }

    @Override
    public boolean dispatchDueTask(Long taskId) {
        if (taskId == null || taskId <= 0) return false;
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        if (task == null || StrUtil.isBlank(task.getProviderTaskId())) return false;
        Date now = new Date();
        if (MediaTaskStatus.WAIT_CALLBACK.name().equals(task.getStatus())) {
            if (task.getCallbackDeadline() == null || task.getCallbackDeadline().after(now)) return false;
            mediaGenFanInSupport.renewParentLeaseIfFanIn(
                    task.getBizTaskType(), task.getBizTaskId(), task.getParentTaskId());
            if (!transitionToPoll(task)) return false;
            task = rightHandMediaTaskMapper.selectById(taskId);
        }
        if (task == null
                || !List.of("WAIT_POLL", "PROCESSING", "PENDING", "RUNNING").contains(task.getStatus())
                || task.getNextPollTime() == null
                || task.getNextPollTime().after(now)
                || StrUtil.isBlank(task.getProviderTaskId())) return false;
        return dispatchSingleTask(task);
    }

    @Override
    public int transitionExpiredCallbacks(int batchSize) {
        LambdaQueryWrapper<RightHandMediaTask> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(RightHandMediaTask::getStatus, MediaTaskStatus.WAIT_CALLBACK.name());
        wrapper.le(RightHandMediaTask::getCallbackDeadline, new Date());
        wrapper.orderByAsc(RightHandMediaTask::getCallbackDeadline);
        wrapper.last("LIMIT " + batchSize);

        List<RightHandMediaTask> tasks = rightHandMediaTaskMapper.selectList(wrapper);
        if (tasks == null || tasks.isEmpty()) {
            return 0;
        }

        int transitioned = 0;
        for (RightHandMediaTask task : tasks) {
            try {
                mediaGenFanInSupport.renewParentLeaseIfFanIn(
                        task.getBizTaskType(), task.getBizTaskId(), task.getParentTaskId());
                transitioned += transitionToPoll(task) ? 1 : 0;
            } catch (Exception ex) {
                log.warn(Messages.get(
                        "log.application_core.media.service.impl.task_dispatch_service_impl.7",
                        task.getId(),
                        ex.getMessage()));
            }
        }
        return transitioned;
    }

    @Override
    public int closeTimeoutTasks(int batchSize) {
        List<RightHandMediaTask> tasks = loadLivenessCandidates(batchSize);
        if (tasks == null || tasks.isEmpty()) {
            return 0;
        }

        Date now = new Date();
        int reconciled = 0;
        for (RightHandMediaTask task : tasks) {
            ScheduleStrategy strategy = parseStrategySnapshot(task);
            if (Objects.isNull(strategy)) {
                continue;
            }
            Date acceptedAt =
                    Objects.nonNull(task.getUpstreamAcceptTime()) ? task.getUpstreamAcceptTime() : task.getCreateTime();
            if (Objects.isNull(acceptedAt)) {
                continue;
            }
            Date lastProgressAt = Objects.nonNull(task.getLastProgressTime()) ? task.getLastProgressTime() : acceptedAt;
            TaskLivenessDecider.Verdict verdict = TaskLivenessDecider.decide(
                    now.getTime(),
                    acceptedAt.getTime(),
                    lastProgressAt.getTime(),
                    strategy.effectiveMaxLifeSeconds(),
                    strategy.effectiveProgressTimeoutSeconds());
            if (TaskLivenessDecider.Verdict.ALIVE.equals(verdict)) {
                continue;
            }
            reconciled += reconcileAfterLivenessThreshold(task, verdict) ? 1 : 0;
        }
        return reconciled;
    }

    private List<RightHandMediaTask> loadLivenessCandidates(int batchSize) {
        int limit = Math.max(batchSize, 1);
        Map<Long, RightHandMediaTask> candidates = new LinkedHashMap<>();

        LambdaQueryWrapper<RightHandMediaTask> acceptedQuery = newLivenessQuery();
        acceptedQuery.isNotNull(RightHandMediaTask::getUpstreamAcceptTime);
        acceptedQuery.orderByAsc(RightHandMediaTask::getUpstreamAcceptTime, RightHandMediaTask::getId);
        acceptedQuery.last("LIMIT " + limit);
        appendCandidates(candidates, rightHandMediaTaskMapper.selectList(acceptedQuery));

        LambdaQueryWrapper<RightHandMediaTask> progressQuery = newLivenessQuery();
        progressQuery.isNotNull(RightHandMediaTask::getLastProgressTime);
        progressQuery.orderByAsc(RightHandMediaTask::getLastProgressTime, RightHandMediaTask::getId);
        progressQuery.last("LIMIT " + limit);
        appendCandidates(candidates, rightHandMediaTaskMapper.selectList(progressQuery));

        LambdaQueryWrapper<RightHandMediaTask> legacyQuery = newLivenessQuery();
        legacyQuery.and(wrapper -> wrapper.isNull(RightHandMediaTask::getUpstreamAcceptTime)
                .or()
                .isNull(RightHandMediaTask::getLastProgressTime));
        legacyQuery.orderByAsc(RightHandMediaTask::getCreateTime, RightHandMediaTask::getId);
        legacyQuery.last("LIMIT " + limit);
        appendCandidates(candidates, rightHandMediaTaskMapper.selectList(legacyQuery));
        return new ArrayList<>(candidates.values());
    }

    private LambdaQueryWrapper<RightHandMediaTask> newLivenessQuery() {
        LambdaQueryWrapper<RightHandMediaTask> wrapper = new LambdaQueryWrapper<>();
        wrapper.select(
                RightHandMediaTask::getId,
                RightHandMediaTask::getUserId,
                RightHandMediaTask::getProjectId,
                RightHandMediaTask::getModelName,
                RightHandMediaTask::getMediaType,
                RightHandMediaTask::getProtocol,
                RightHandMediaTask::getProviderTaskId,
                RightHandMediaTask::getStatus,
                RightHandMediaTask::getBatchId,
                RightHandMediaTask::getBizTaskId,
                RightHandMediaTask::getBizTaskType,
                RightHandMediaTask::getParentTaskId,
                RightHandMediaTask::getBillingTraceId,
                RightHandMediaTask::getFrozenAmount,
                RightHandMediaTask::getScheduleSnapshotJson,
                RightHandMediaTask::getUpstreamAcceptTime,
                RightHandMediaTask::getLastProgressTime,
                RightHandMediaTask::getNextPollTime,
                RightHandMediaTask::getCreateTime,
                RightHandMediaTask::getUpdateTime);
        wrapper.in(
                RightHandMediaTask::getStatus,
                MediaTaskStatus.WAIT_POLL.name(),
                MediaTaskStatus.WAIT_CALLBACK.name(),
                MediaTaskStatus.PROCESSING.name(),
                MediaTaskStatus.PENDING.name(),
                MediaTaskStatus.RUNNING.name());
        wrapper.isNotNull(RightHandMediaTask::getProviderTaskId);
        wrapper.ne(RightHandMediaTask::getProviderTaskId, "");
        Date now = new Date();
        wrapper.and(item ->
                item.isNull(RightHandMediaTask::getNextPollTime).or().le(RightHandMediaTask::getNextPollTime, now));
        wrapper.and(item -> item.isNull(RightHandMediaTask::getUpdateTime)
                .or()
                .le(
                        RightHandMediaTask::getUpdateTime,
                        new Date(now.getTime() - LIVENESS_RECONCILE_MIN_INTERVAL_SECONDS * 1000L)));
        return wrapper;
    }

    private void appendCandidates(Map<Long, RightHandMediaTask> target, List<RightHandMediaTask> source) {
        if (source == null || source.isEmpty()) {
            return;
        }
        for (RightHandMediaTask task : source) {
            if (Objects.nonNull(task) && Objects.nonNull(task.getId())) {
                target.putIfAbsent(task.getId(), task);
            }
        }
    }

    private boolean reconcileAfterLivenessThreshold(RightHandMediaTask task, TaskLivenessDecider.Verdict verdict) {
        mediaGenFanInSupport.renewParentLeaseIfFanIn(
                task.getBizTaskType(), task.getBizTaskId(), task.getParentTaskId());
        QueryAttempt attempt = queryUpstream(task);
        if (attempt.deferred()) return false;
        if (attempt.localTerminal()) return true;
        ProviderTaskResult upstream = attempt.result();
        if (Objects.isNull(upstream) || StrUtil.isBlank(upstream.getStatus())) {
            recordUpstreamAnomaly(
                    task,
                    verdict,
                    Messages.get("error.application_core.media.service.impl.task_dispatch_service_impl.2"),
                    null);
            return false;
        }
        if (!Boolean.TRUE.equals(upstream.getQuerySuccessful())) {
            recordUpstreamAnomaly(
                    task,
                    verdict,
                    StrUtil.blankToDefault(
                            upstream.getErrorMessage(),
                            Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.14")),
                    upstream);
            return false;
        }
        String upstreamStatus = upstream.getStatus();
        if (MediaTaskStatus.PROCESSING.name().equals(upstreamStatus)) {
            if ("running".equalsIgnoreCase(upstream.getProviderStatus())) {
                markHeartUpstreamRunning(task);
            } else {
                markUpstreamProgress(task);
            }
            log.info(Messages.get(
                    "log.application_core.media.service.impl.task_dispatch_service_impl.8",
                    task.getId(),
                    task.getProviderTaskId(),
                    verdict));
            return false;
        }
        if (!Boolean.TRUE.equals(upstream.getTerminalConfirmed())) {
            recordUpstreamAnomaly(
                    task,
                    verdict,
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.72"),
                    upstream);
            return false;
        }
        boolean won = taskCompletionService.completeTask(task.getId(), upstream);
        String finalStatus = won ? upstreamStatus : currentTaskStatus(task.getId(), task.getStatus());
        if (anomalyRegistry != null
                && (MediaTaskStatus.SUCCEEDED.name().equals(finalStatus)
                        || MediaTaskStatus.FAILED.name().equals(finalStatus))) {
            anomalyRegistry.resolveTerminal(task.getId(), finalStatus, "UPSTREAM_" + finalStatus);
        }
        log.info(Messages.get(
                "log.application_core.media.service.impl.task_dispatch_service_impl.9",
                task.getId(),
                upstreamStatus,
                verdict,
                won));
        return won;
    }

    @Override
    public void markUpstreamProgress(RightHandMediaTask task) {
        if (Objects.isNull(task) || Objects.isNull(task.getId())) {
            return;
        }
        Date now = new Date();
        LambdaUpdateWrapper<RightHandMediaTask> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(RightHandMediaTask::getId, task.getId());
        wrapper.in(
                RightHandMediaTask::getStatus,
                MediaTaskStatus.WAIT_POLL.name(),
                MediaTaskStatus.WAIT_CALLBACK.name(),
                MediaTaskStatus.PROCESSING.name(),
                MediaTaskStatus.PENDING.name(),
                MediaTaskStatus.RUNNING.name());
        wrapper.set(RightHandMediaTask::getLastProgressTime, now);
        wrapper.set(RightHandMediaTask::getErrorMessage, null);
        wrapper.set(
                RightHandMediaTask::getUpdateBy,
                Objects.nonNull(task.getUserId()) ? String.valueOf(task.getUserId()) : "");
        wrapper.set(RightHandMediaTask::getUpdateTime, now);
        try {
            int changed = rightHandMediaTaskMapper.update(null, wrapper);
            if (changed > 0 && anomalyRegistry != null) {
                anomalyRegistry.resolveTerminal(task.getId(), MediaTaskStatus.PROCESSING.name(), "UPSTREAM_RECOVERED");
            }
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.service.impl.task_dispatch_service_impl.10",
                    task.getId(),
                    ex.getMessage()));
        }
    }

    /** Persists real upstream RUNNING for a Heart-accepted task and notifies canvas viewers once per transition. */
    public void markHeartUpstreamRunning(RightHandMediaTask task) {
        if (Objects.isNull(task) || Objects.isNull(task.getId())) return;
        Date now = new Date();
        LambdaUpdateWrapper<RightHandMediaTask> running = new LambdaUpdateWrapper<>();
        running.eq(RightHandMediaTask::getId, task.getId());
        running.in(
                RightHandMediaTask::getStatus,
                MediaTaskStatus.PENDING.name(),
                MediaTaskStatus.WAIT_POLL.name(),
                MediaTaskStatus.PROCESSING.name());
        running.set(RightHandMediaTask::getStatus, MediaTaskStatus.RUNNING.name());
        running.set(RightHandMediaTask::getLastProgressTime, now);
        running.set(RightHandMediaTask::getErrorMessage, null);
        running.set(
                RightHandMediaTask::getUpdateBy,
                Objects.nonNull(task.getUserId()) ? String.valueOf(task.getUserId()) : "");
        running.set(RightHandMediaTask::getUpdateTime, now);
        int changed = rightHandMediaTaskMapper.update(null, running);
        if (changed > 0) {
            eventPublisher.publishEvent(new MediaTaskProgressEvent(this, task.getId(), MediaTaskStatus.RUNNING.name()));
        } else {
            markUpstreamProgress(task);
        }
    }

    @Override
    public void scheduleImmediatePoll(RightHandMediaTask task) {
        if (Objects.isNull(task) || Objects.isNull(task.getId())) {
            return;
        }
        Date now = new Date();
        LambdaUpdateWrapper<RightHandMediaTask> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(RightHandMediaTask::getId, task.getId());
        wrapper.in(
                RightHandMediaTask::getStatus,
                MediaTaskStatus.WAIT_POLL.name(),
                MediaTaskStatus.WAIT_CALLBACK.name(),
                MediaTaskStatus.PROCESSING.name());
        wrapper.set(RightHandMediaTask::getStatus, MediaTaskStatus.WAIT_POLL.name());
        wrapper.set(RightHandMediaTask::getNextPollTime, now);
        wrapper.set(
                RightHandMediaTask::getUpdateBy,
                Objects.nonNull(task.getUserId()) ? String.valueOf(task.getUserId()) : "");
        wrapper.set(RightHandMediaTask::getUpdateTime, now);
        rightHandMediaTaskMapper.update(null, wrapper);
    }

    @Override
    public boolean scheduleImmediatePollIfWaitingCallback(RightHandMediaTask task) {
        if (Objects.isNull(task) || Objects.isNull(task.getId())) {
            return false;
        }
        Date now = new Date();
        LambdaUpdateWrapper<RightHandMediaTask> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(RightHandMediaTask::getId, task.getId());
        wrapper.eq(RightHandMediaTask::getStatus, MediaTaskStatus.WAIT_CALLBACK.name());
        wrapper.set(RightHandMediaTask::getStatus, MediaTaskStatus.WAIT_POLL.name());
        wrapper.set(RightHandMediaTask::getNextPollTime, now);
        wrapper.set(
                RightHandMediaTask::getUpdateBy,
                Objects.nonNull(task.getUserId()) ? String.valueOf(task.getUserId()) : "");
        wrapper.set(RightHandMediaTask::getUpdateTime, now);
        return rightHandMediaTaskMapper.update(null, wrapper) > 0;
    }

    private void recordUpstreamAnomaly(
            RightHandMediaTask task, TaskLivenessDecider.Verdict verdict, String reason, ProviderTaskResult upstream) {
        String safeReason = MediaTaskPayloadSanitizer.sanitizeForStorage("上游状态待确认:"
                + StrUtil.blankToDefault(
                        reason,
                        Messages.get("error.application_core.media.service.impl.task_dispatch_service_impl.3")));
        if (safeReason.length() > 240) {
            safeReason = safeReason.substring(0, 240);
        }
        LambdaUpdateWrapper<RightHandMediaTask> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(RightHandMediaTask::getId, task.getId());
        wrapper.in(
                RightHandMediaTask::getStatus,
                MediaTaskStatus.WAIT_POLL.name(),
                MediaTaskStatus.WAIT_CALLBACK.name(),
                MediaTaskStatus.PROCESSING.name(),
                MediaTaskStatus.PENDING.name(),
                MediaTaskStatus.RUNNING.name());
        wrapper.set(RightHandMediaTask::getErrorMessage, safeReason);
        wrapper.set(
                RightHandMediaTask::getUpdateBy,
                Objects.nonNull(task.getUserId()) ? String.valueOf(task.getUserId()) : "");
        wrapper.set(RightHandMediaTask::getUpdateTime, new Date());
        rightHandMediaTaskMapper.update(null, wrapper);
        if (anomalyRegistry != null) {
            anomalyRegistry.recordQueryFailure(task, safeReason, upstream);
        }

        UPSTREAM_ANOMALY_LOG.warn(
                "taskId={} providerTaskId={} projectId={} userId={} bizTaskType={} bizTaskId={} batchId={} "
                        + "model={} protocol={} status={} providerStatus={} verdict={} acceptTime={} lastProgressTime={} "
                        + "billingTraceId={} frozenAmount={} reason={}",
                task.getId(),
                task.getProviderTaskId(),
                task.getProjectId(),
                task.getUserId(),
                task.getBizTaskType(),
                task.getBizTaskId(),
                task.getBatchId(),
                task.getModelName(),
                task.getProtocol(),
                task.getStatus(),
                Objects.isNull(upstream) ? null : upstream.getProviderStatus(),
                verdict,
                task.getUpstreamAcceptTime(),
                task.getLastProgressTime(),
                task.getBillingTraceId(),
                task.getFrozenAmount(),
                safeReason);
    }

    @Override
    public int closeStaleUnsubmittedTasks(int batchSize) {
        final long composeUnsubmittedMaxLifeMs = 600L * 1000L;
        LambdaQueryWrapper<RightHandMediaTask> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(RightHandMediaTask::getStatus, MediaTaskStatus.PENDING.name());
        wrapper.and(w ->
                w.isNull(RightHandMediaTask::getProviderTaskId).or().eq(RightHandMediaTask::getProviderTaskId, ""));
        wrapper.and(
                w -> w.eq(
                                RightHandMediaTask::getMediaType,
                                cn.tolim.righthand.application.core.compose.ComposeConstants.MEDIA_TYPE_COMPOSE)
                        .or()
                        .exists(
                                "SELECT 1 FROM right_hand_media_execution_permit p WHERE p.token=right_hand_media_task.execution_permit_token "
                                        + "AND p.state='RELEASED' AND p.execution_mode IN ('SYNC_TEXT','SYNC_IMAGE','SYNC_AUDIO','SUBMITTING')"));
        wrapper.orderByAsc(RightHandMediaTask::getUpdateTime, RightHandMediaTask::getId);
        wrapper.last("LIMIT " + batchSize);

        List<RightHandMediaTask> tasks = rightHandMediaTaskMapper.selectList(wrapper);
        if (tasks == null || tasks.isEmpty()) {
            return 0;
        }
        Date now = new Date();
        int closed = 0;
        for (RightHandMediaTask task : tasks) {
            Date pendingSince = Objects.nonNull(task.getUpdateTime()) ? task.getUpdateTime() : task.getCreateTime();
            if (Objects.isNull(pendingSince)) {
                continue;
            }
            boolean compose = cn.tolim.righthand.application.core.compose.ComposeConstants.MEDIA_TYPE_COMPOSE.equals(
                    task.getMediaType());
            if (!compose || now.getTime() - pendingSince.getTime() > composeUnsubmittedMaxLifeMs) {
                boolean won = compose
                        ? taskCompletionService.requeueUnsubmittedTask(task.getId())
                        : taskCompletionService.closeUnsubmittedTask(task.getId(), "任务超时: 提交未完成");
                log.info(Messages.get(
                        "log.application_core.media.service.impl.task_dispatch_service_impl.11",
                        task.getId(),
                        compose,
                        won));
                if (won) {
                    closed++;
                }
            }
        }
        return closed;
    }

    private boolean dispatchSingleTask(RightHandMediaTask task) {
        ScheduleStrategy strategy = parseStrategySnapshot(task);
        if (Objects.isNull(strategy)) {
            return false;
        }

        int retryCount = task.getRetryCount() == null ? 0 : task.getRetryCount();
        int retryBackoffCeiling = Math.max(strategy.getMaxRetryCount(), 1);
        int backoffAttempt = Math.min(retryCount, retryBackoffCeiling - 1);
        int nextRetryCount = retryCount >= retryBackoffCeiling ? retryCount : retryCount + 1;
        int nextInterval = calculateNextInterval(strategy, backoffAttempt);
        Date nextPollTime = new Date(System.currentTimeMillis() + (long) nextInterval * 1000L);
        String userStr = task.getUserId() != null ? String.valueOf(task.getUserId()) : "";

        LambdaUpdateWrapper<RightHandMediaTask> casWrapper = new LambdaUpdateWrapper<>();
        casWrapper.eq(RightHandMediaTask::getId, task.getId());
        casWrapper.in(
                RightHandMediaTask::getStatus,
                MediaTaskStatus.WAIT_POLL.name(),
                MediaTaskStatus.PROCESSING.name(),
                MediaTaskStatus.PENDING.name(),
                MediaTaskStatus.RUNNING.name());
        casWrapper.eq(RightHandMediaTask::getProviderTaskId, task.getProviderTaskId());
        casWrapper.eq(RightHandMediaTask::getNextPollTime, task.getNextPollTime());
        casWrapper.set(RightHandMediaTask::getNextPollTime, nextPollTime);
        casWrapper.set(RightHandMediaTask::getRetryCount, nextRetryCount);
        casWrapper.set(RightHandMediaTask::getUpdateBy, userStr);
        casWrapper.set(RightHandMediaTask::getUpdateTime, new Date());

        int rows = rightHandMediaTaskMapper.update(null, casWrapper);
        if (rows == 0) {
            return false;
        }

        mediaGenFanInSupport.renewParentLeaseIfFanIn(
                task.getBizTaskType(), task.getBizTaskId(), task.getParentTaskId());

        QueryAttempt attempt = queryUpstream(task);
        if (attempt.deferred()) return false;
        if (attempt.localTerminal()) return true;
        ProviderTaskResult taskResult = attempt.result();
        if (Objects.isNull(taskResult)) {
            recordUpstreamAnomaly(
                    task,
                    TaskLivenessDecider.Verdict.ALIVE,
                    Messages.get("error.application_core.media.service.impl.task_dispatch_service_impl.2"),
                    null);
            return false;
        }

        if (!Boolean.TRUE.equals(taskResult.getQuerySuccessful())) {
            recordUpstreamAnomaly(
                    task,
                    TaskLivenessDecider.Verdict.ALIVE,
                    StrUtil.blankToDefault(
                            taskResult.getErrorMessage(),
                            Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.14")),
                    taskResult);
            return false;
        }

        if (MediaTaskStatus.PROCESSING.name().equals(taskResult.getStatus())) {
            if ("running".equalsIgnoreCase(taskResult.getProviderStatus())) {
                markHeartUpstreamRunning(task);
            } else {
                markUpstreamProgress(task);
            }
            if (Objects.equals(
                    task.getMediaType(),
                    cn.tolim.righthand.application.core.compose.ComposeConstants.MEDIA_TYPE_COMPOSE)) {
                composeCompletionService.onProgress(task, taskResult.getProgress());
            }
            return false;
        }

        if (!Boolean.TRUE.equals(taskResult.getTerminalConfirmed())) {
            recordUpstreamAnomaly(
                    task,
                    TaskLivenessDecider.Verdict.ALIVE,
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.72"),
                    taskResult);
            return false;
        }

        boolean won = taskCompletionService.completeTask(task.getId(), taskResult);
        String finalStatus = won ? taskResult.getStatus() : currentTaskStatus(task.getId(), task.getStatus());
        if (anomalyRegistry != null
                && (MediaTaskStatus.SUCCEEDED.name().equals(finalStatus)
                        || MediaTaskStatus.FAILED.name().equals(finalStatus))) {
            anomalyRegistry.resolveTerminal(task.getId(), finalStatus, "UPSTREAM_" + finalStatus);
        }
        return won;
    }

    private boolean transitionToPoll(RightHandMediaTask task) {
        String userStr = task.getUserId() != null ? String.valueOf(task.getUserId()) : "";

        LambdaUpdateWrapper<RightHandMediaTask> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(RightHandMediaTask::getId, task.getId());
        wrapper.eq(RightHandMediaTask::getStatus, MediaTaskStatus.WAIT_CALLBACK.name());
        wrapper.set(RightHandMediaTask::getStatus, MediaTaskStatus.WAIT_POLL.name());
        wrapper.set(RightHandMediaTask::getNextPollTime, new Date());
        wrapper.set(RightHandMediaTask::getUpdateBy, userStr);
        wrapper.set(RightHandMediaTask::getUpdateTime, new Date());

        int rows = rightHandMediaTaskMapper.update(null, wrapper);
        if (rows > 0) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.task_dispatch_service_impl.12", task.getId()));
        }
        return rows > 0;
    }

    private record QueryAttempt(ProviderTaskResult result, boolean deferred, boolean localTerminal) {}

    private QueryAttempt queryUpstream(RightHandMediaTask task) {
        var lock = queryLocks.getLock("right-hand:media:upstream-query:" + task.getId());
        if (!lock.tryLock()) return new QueryAttempt(null, true, false);
        try {
            ProviderTaskResult result = queryUpstreamCaptured(task);
            ScheduleStrategy strategy = parseStrategySnapshot(task);
            boolean terminal = queryTracker.record(task, result, strategy.getMaxConsecutiveQueryFailures());
            return new QueryAttempt(result, false, terminal);
        } finally {
            lock.unlock();
        }
    }

    private ProviderTaskResult queryUpstreamCaptured(RightHandMediaTask task) {
        if (task == null || StrUtil.isBlank(task.getProviderTaskId())) return null;
        try (var requestLog = cn.tolim.righthand.application.core.model.requestlog.ModelRequestLogCapture.task(task)) {
            if (Objects.equals(
                    task.getMediaType(),
                    cn.tolim.righthand.application.core.compose.ComposeConstants.MEDIA_TYPE_COMPOSE)) {
                VideoProviderClient composeClient = resolveVideoClient(task.getProtocol());
                if (Objects.isNull(composeClient)) {
                    log.warn(Messages.get(
                            "log.application_core.media.service.impl.task_dispatch_service_impl.13",
                            task.getId(),
                            task.getProtocol()));
                    return null;
                }
                return composeClient.query(null, task.getProviderTaskId());
            }
            AiModelConfigVo modelConfig = taskConfigurationResolver.resolveForQuery(task);
            if (Objects.isNull(modelConfig)) {
                log.warn(Messages.get(
                        "log.application_core.media.service.impl.task_dispatch_service_impl.14",
                        task.getId(),
                        task.getModelName()));
                return null;
            }

            if (ModelInvocationModes.isHeart(modelConfig.getInvocationMode())) {
                return heartTaskStateService.query(task);
            }

            if (Objects.equals(task.getMediaType(), MediaType.IMAGE.name())) {
                ImageProviderClient client = resolveImageClient(task.getProtocol());
                if (Objects.isNull(client)) {
                    return null;
                }
                return client.query(modelConfig, task.getProviderTaskId());
            } else if (Objects.equals(task.getMediaType(), MediaType.VIDEO.name())) {
                VideoProviderClient client = resolveVideoClient(task.getProtocol());
                if (Objects.isNull(client)) {
                    return null;
                }
                return client.query(modelConfig, task.getProviderTaskId());
            } else if (Objects.equals(task.getMediaType(), MediaType.AUDIO.name())) {
                cn.tolim.righthand.application.core.media.provider.AudioProviderClient client =
                        resolveAudioClient(task.getProtocol());
                if (Objects.nonNull(client)) {
                    return client.query(modelConfig, task.getProviderTaskId());
                }
                VideoProviderClient videoClient = resolveVideoClient(task.getProtocol());
                return videoClient == null ? null : videoClient.query(modelConfig, task.getProviderTaskId());
            } else {
                TextProviderClient client = resolveTextClient(task.getProtocol());
                if (Objects.isNull(client)) {
                    return null;
                }
                return client.query(modelConfig, task.getProviderTaskId());
            }
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.service.impl.task_dispatch_service_impl.15",
                    task.getId(),
                    ex.getMessage()));
            return null;
        }
    }

    @Override
    public TaskRecheckResult recheckTask(Long taskId, boolean confirmFailure, String reason) {
        return recheckTask(taskId, confirmFailure, reason, null);
    }

    @Override
    public TaskRecheckResult recheckTask(Long taskId, boolean confirmFailure, String reason, Long operatorId) {
        if (confirmFailure && (operatorId == null || operatorId <= 0))
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.media.service.impl.task_dispatch_service_impl.1"));
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        if (task == null) {
            return TaskRecheckResult.builder()
                    .taskId(taskId)
                    .outcome("NOT_FOUND")
                    .message("任务不存在")
                    .build();
        }
        if (MediaTaskStatus.PENDING.name().equals(task.getStatus()) && StrUtil.isBlank(task.getProviderTaskId())) {
            var reconciler = submissionReconciliations.getIfAvailable();
            if (reconciler != null) reconciler.reconcileSubmissionNow(taskId);
            task = rightHandMediaTaskMapper.selectById(taskId);
            if (task == null)
                return TaskRecheckResult.builder()
                        .taskId(taskId)
                        .outcome("NOT_FOUND")
                        .message("任务不存在")
                        .build();
        }
        if (MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())
                || MediaTaskStatus.FAILED.name().equals(task.getStatus())
                || MediaTaskStatus.CANCELLED.name().equals(task.getStatus())) {
            submissionReconciliations.getObject().reconcileSubmissionNow(taskId);
            if (anomalyRegistry != null) {
                anomalyRegistry.resolveTerminal(taskId, task.getStatus(), "TASK_ALREADY_" + task.getStatus());
            }
            return TaskRecheckResult.builder()
                    .taskId(taskId)
                    .outcome("ALREADY_TERMINAL")
                    .taskStatus(task.getStatus())
                    .terminal(true)
                    .querySuccessful(true)
                    .build();
        }
        var reconciler = submissionReconciliations.getIfAvailable();
        var localReview =
                reconciler == null ? java.util.Optional.<String>empty() : reconciler.loadLocalReviewReason(taskId);
        if (localReview.isPresent()) {
            return TaskRecheckResult.builder()
                    .taskId(taskId)
                    .outcome("LOCAL_REVIEW_REQUIRED")
                    .taskStatus(task.getStatus())
                    .terminal(false)
                    .querySuccessful(false)
                    .message(localReview.get())
                    .build();
        }
        QueryAttempt attempt = queryUpstream(task);
        if (attempt.deferred())
            return TaskRecheckResult.builder()
                    .taskId(taskId)
                    .taskStatus(task.getStatus())
                    .outcome("QUERY_IN_PROGRESS")
                    .terminal(false)
                    .querySuccessful(false)
                    .message("任务正在查询中")
                    .build();
        if (attempt.localTerminal())
            return TaskRecheckResult.builder()
                    .taskId(taskId)
                    .taskStatus(currentTaskStatus(taskId, task.getStatus()))
                    .outcome("TERMINATED")
                    .terminal(true)
                    .querySuccessful(false)
                    .message("上游连续查询失败，任务已结束并退还积分")
                    .build();
        ProviderTaskResult result = attempt.result();
        if (result != null && Boolean.TRUE.equals(result.getQuerySuccessful())) {
            if (Boolean.TRUE.equals(result.getTerminalConfirmed())) {
                boolean won = taskCompletionService.completeTask(taskId, result);
                String finalStatus = won ? result.getStatus() : currentTaskStatus(taskId, task.getStatus());
                boolean terminal = MediaTaskStatus.SUCCEEDED.name().equals(finalStatus)
                        || MediaTaskStatus.FAILED.name().equals(finalStatus)
                        || MediaTaskStatus.CANCELLED.name().equals(finalStatus);
                if (terminal && anomalyRegistry != null) {
                    anomalyRegistry.resolveTerminal(taskId, finalStatus, "UPSTREAM_" + finalStatus);
                }
                return TaskRecheckResult.builder()
                        .taskId(taskId)
                        .outcome(won ? "TERMINATED" : terminal ? "CAS_LOST" : "STATE_CHANGED")
                        .taskStatus(finalStatus)
                        .providerStatus(result.getProviderStatus())
                        .terminal(terminal)
                        .querySuccessful(true)
                        .build();
            }
            if ("running".equalsIgnoreCase(result.getProviderStatus())) {
                markHeartUpstreamRunning(task);
            } else {
                markUpstreamProgress(task);
            }
            return TaskRecheckResult.builder()
                    .taskId(taskId)
                    .outcome("UPSTREAM_PROCESSING")
                    .taskStatus(task.getStatus())
                    .providerStatus(result.getProviderStatus())
                    .terminal(false)
                    .querySuccessful(true)
                    .message("上游仍在处理")
                    .build();
        }
        if (!confirmFailure) {
            return TaskRecheckResult.builder()
                    .taskId(taskId)
                    .outcome("QUERY_UNAVAILABLE")
                    .taskStatus(task.getStatus())
                    .providerStatus(result == null ? null : result.getProviderStatus())
                    .terminal(false)
                    .querySuccessful(false)
                    .message(result == null ? "上游查询无响应" : result.getErrorMessage())
                    .build();
        }
        boolean won = taskCompletionService.completeManualFailure(taskId, task.getUpdateTime(), operatorId, reason);
        String finalStatus = won ? MediaTaskStatus.FAILED.name() : currentTaskStatus(taskId, task.getStatus());
        boolean terminal = MediaTaskStatus.SUCCEEDED.name().equals(finalStatus)
                || MediaTaskStatus.FAILED.name().equals(finalStatus)
                || MediaTaskStatus.CANCELLED.name().equals(finalStatus);
        if (terminal && anomalyRegistry != null) {
            anomalyRegistry.resolveTerminal(taskId, finalStatus, won ? "MANUAL_FAILED" : "TASK_ALREADY_" + finalStatus);
        }
        return TaskRecheckResult.builder()
                .taskId(taskId)
                .outcome(won ? "TERMINATED" : terminal ? "CAS_LOST" : "STATE_CHANGED")
                .taskStatus(finalStatus)
                .terminal(terminal)
                .querySuccessful(false)
                .build();
    }

    private String currentTaskStatus(Long taskId, String fallback) {
        RightHandMediaTask current = rightHandMediaTaskMapper.selectById(taskId);
        return current == null || StrUtil.isBlank(current.getStatus()) ? fallback : current.getStatus();
    }

    @Override
    public AuthoritativeProviderTaskQuery queryAuthoritativeProviderTask(RightHandMediaTask task) {
        if (task == null || StrUtil.isBlank(task.getProviderTaskId())) {
            return AuthoritativeProviderTaskQuery.unknown("KNOWN_TASK_QUERY", "PROVIDER_TASK_ID_MISSING");
        }
        String protocol = StrUtil.blankToDefault(task.getProtocol(), "UNKNOWN");
        QueryAttempt attempt = queryUpstream(task);
        if (attempt.deferred() || attempt.localTerminal())
            return AuthoritativeProviderTaskQuery.unknown(
                    protocol, attempt.localTerminal() ? "LOCAL_TASK_TERMINATED" : "QUERY_IN_PROGRESS");
        ProviderTaskResult result = attempt.result();
        return result == null
                ? AuthoritativeProviderTaskQuery.unknown(protocol, "QUERY_RESULT_MISSING_OR_FAILED")
                : AuthoritativeProviderTaskQuery.evidence(protocol, result);
    }

    @Override
    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public boolean attachAcceptedProviderTask(Long taskId, String providerTaskId) {
        if (taskId == null || StrUtil.isBlank(providerTaskId)) return false;
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        if (task == null) return false;
        if (MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())
                || MediaTaskStatus.FAILED.name().equals(task.getStatus())
                || MediaTaskStatus.CANCELLED.name().equals(task.getStatus())) return true;
        if (StrUtil.isNotBlank(task.getProviderTaskId()) && !Objects.equals(task.getProviderTaskId(), providerTaskId))
            return false;
        if (Objects.equals(task.getProviderTaskId(), providerTaskId)
                && (MediaTaskStatus.WAIT_POLL.name().equals(task.getStatus())
                        || MediaTaskStatus.WAIT_CALLBACK.name().equals(task.getStatus())
                        || MediaTaskStatus.PROCESSING.name().equals(task.getStatus())
                        || MediaTaskStatus.PENDING.name().equals(task.getStatus())
                        || MediaTaskStatus.RUNNING.name().equals(task.getStatus()))) return true;

        task.setProviderTaskId(providerTaskId);
        if (Objects.equals(
                task.getMediaType(), cn.tolim.righthand.application.core.compose.ComposeConstants.MEDIA_TYPE_COMPOSE)) {
            initComposeDispatchSchedule(task);
        } else {
            AiModelConfigVo modelConfig = taskConfigurationResolver.resolveForQuery(task);
            if (modelConfig == null) return false;
            initDispatchSchedule(task, modelConfig);
            if (!MediaTaskStatus.WAIT_POLL.name().equals(task.getStatus())
                    && !MediaTaskStatus.WAIT_CALLBACK.name().equals(task.getStatus())) {
                task.setStatus(MediaTaskStatus.PROCESSING.name());
                task.setNextPollTime(new Date());
            }
        }
        LambdaUpdateWrapper<RightHandMediaTask> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandMediaTask::getId, taskId);
        update.notIn(
                RightHandMediaTask::getStatus,
                MediaTaskStatus.SUCCEEDED.name(),
                MediaTaskStatus.FAILED.name(),
                MediaTaskStatus.CANCELLED.name());
        update.and(provider -> provider.isNull(RightHandMediaTask::getProviderTaskId)
                .or()
                .eq(RightHandMediaTask::getProviderTaskId, "")
                .or()
                .eq(RightHandMediaTask::getProviderTaskId, providerTaskId));
        update.set(RightHandMediaTask::getProviderTaskId, providerTaskId);
        update.set(RightHandMediaTask::getStatus, task.getStatus());
        update.set(RightHandMediaTask::getDispatchMode, task.getDispatchMode());
        update.set(RightHandMediaTask::getScheduleSnapshotJson, task.getScheduleSnapshotJson());
        update.set(RightHandMediaTask::getNextPollTime, task.getNextPollTime());
        update.set(RightHandMediaTask::getCallbackDeadline, task.getCallbackDeadline());
        update.set(RightHandMediaTask::getUpstreamAcceptTime, task.getUpstreamAcceptTime());
        update.set(RightHandMediaTask::getLastProgressTime, task.getLastProgressTime());
        update.set(RightHandMediaTask::getUpdateTime, new Date());
        boolean attached = rightHandMediaTaskMapper.update(null, update) == 1;
        if (attached) executionPermits.acceptUpstreamTask(task.getExecutionPermitToken());
        return attached;
    }

    private int calculateNextInterval(ScheduleStrategy strategy, int retryCount) {
        double base = strategy.getBaseIntervalSeconds();
        double factor = strategy.getBackoffFactor();
        int max = strategy.getMaxIntervalSeconds();

        double interval = base * Math.pow(factor, retryCount);
        return (int) Math.min(interval, max);
    }

    private ScheduleStrategy resolveStrategy(RightHandMediaTask task, AiModelConfigVo modelConfig) {
        if (modelConfig != null && looksLikeJsonObject(modelConfig.getScheduleStrategyJson())) {
            try {
                ScheduleStrategy strategy =
                        JSONUtil.toBean(modelConfig.getScheduleStrategyJson(), ScheduleStrategy.class);
                if (Objects.nonNull(strategy) && StrUtil.isNotBlank(strategy.getDispatchMode())) {
                    mergeProviderCallbackCapability(strategy, modelConfig);
                    log.debug(Messages.get(
                            "log.application_core.media.service.impl.task_dispatch_service_impl.16",
                            modelConfig.getModelCode()));
                    return strategy;
                }
            } catch (Exception ex) {
                log.warn(
                        Messages.get(
                                "log.application_core.media.service.impl.task_dispatch_service_impl.17",
                                modelConfig.getModelCode()),
                        ex);
            }
        }

        if (modelConfig != null && looksLikeJsonObject(modelConfig.getProviderScheduleStrategyJson())) {
            try {
                ScheduleStrategy strategy =
                        JSONUtil.toBean(modelConfig.getProviderScheduleStrategyJson(), ScheduleStrategy.class);
                if (Objects.nonNull(strategy) && StrUtil.isNotBlank(strategy.getDispatchMode())) {
                    mergeProviderCallbackCapability(strategy, modelConfig);
                    log.debug(Messages.get(
                            "log.application_core.media.service.impl.task_dispatch_service_impl.18",
                            modelConfig.getProviderCode()));
                    return strategy;
                }
            } catch (Exception ex) {
                log.warn(
                        Messages.get(
                                "log.application_core.media.service.impl.task_dispatch_service_impl.19",
                                modelConfig.getProviderCode()),
                        ex);
            }
        }

        ScheduleStrategy fallback = defaultStrategyOf(task.getMediaType());
        mergeProviderCallbackCapability(fallback, modelConfig);
        return fallback;
    }

    private static boolean looksLikeJsonObject(String raw) {
        if (StrUtil.isBlank(raw)) {
            return false;
        }
        String trimmed = raw.trim();
        return trimmed.startsWith("{") && trimmed.endsWith("}");
    }

    private void mergeProviderCallbackCapability(ScheduleStrategy strategy, AiModelConfigVo modelConfig) {
        if (modelConfig == null) {
            return;
        }
        if (!ViduCallbackSupport.isCallbackEnabled(modelConfig)) {
            strategy.setSupportsCallback(Boolean.FALSE);
            return;
        }
        if (strategy.getSupportsCallback() == null) {
            strategy.setSupportsCallback(Boolean.TRUE);
        }
    }

    private ScheduleStrategy parseStrategySnapshot(RightHandMediaTask task) {
        if (StrUtil.isBlank(task.getScheduleSnapshotJson())) {
            return null;
        }
        try {
            return JSONUtil.toBean(task.getScheduleSnapshotJson(), ScheduleStrategy.class);
        } catch (Exception ex) {
            log.warn(
                    Messages.get("log.application_core.media.service.impl.task_dispatch_service_impl.20", task.getId()),
                    ex);
            return null;
        }
    }

    private ImageProviderClient resolveImageClient(String protocol) {
        if (StrUtil.isBlank(protocol)) {
            return null;
        }
        List<ImageProviderClient> candidates = imageProviderClients.stream()
                .filter(it -> it.supportsProtocol(protocol))
                .toList();
        return candidates.size() == 1 ? candidates.get(0) : null;
    }

    private VideoProviderClient resolveVideoClient(String protocol) {
        if (StrUtil.isBlank(protocol)) {
            return null;
        }
        List<VideoProviderClient> candidates = videoProviderClients.stream()
                .filter(it -> it.supportsProtocol(protocol))
                .toList();
        return candidates.size() == 1 ? candidates.get(0) : null;
    }

    private TextProviderClient resolveTextClient(String protocol) {
        if (StrUtil.isBlank(protocol)) {
            return null;
        }
        List<TextProviderClient> candidates = textProviderClients.stream()
                .filter(it -> it.supportsProtocol(protocol))
                .toList();
        return candidates.size() == 1 ? candidates.get(0) : null;
    }

    private cn.tolim.righthand.application.core.media.provider.AudioProviderClient resolveAudioClient(String protocol) {
        if (StrUtil.isBlank(protocol)) {
            return null;
        }
        List<cn.tolim.righthand.application.core.media.provider.AudioProviderClient> candidates =
                audioProviderClients.stream()
                        .filter(it -> it.supportsProtocol(protocol))
                        .toList();
        return candidates.size() == 1 ? candidates.get(0) : null;
    }
}
