package com.righthand.model.service;

import com.righthand.communal.page.PageResult;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelChannelEntity;
import com.righthand.model.infrastructure.persistence.ModelChannelRepository;
import com.righthand.model.infrastructure.persistence.ModelHealthStatEntity;
import com.righthand.model.infrastructure.persistence.ModelHealthStatRepository;
import com.righthand.model.infrastructure.persistence.ModelQueueSnapshotEntity;
import com.righthand.model.infrastructure.persistence.ModelQueueSnapshotRepository;
import com.righthand.model.infrastructure.persistence.ModelRequestLogEntity;
import com.righthand.model.infrastructure.persistence.ModelRequestLogRepository;
import com.righthand.model.infrastructure.persistence.ModelSettingEntity;
import com.righthand.model.infrastructure.persistence.ModelSettingRepository;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class ModelRequestLogService {
    private static final String SETTINGS_KEY = "model-request-log.settings";

    private final ModelRequestLogRepository requestLogRepository;
    private final ModelHealthStatRepository healthStatRepository;
    private final ModelQueueSnapshotRepository queueSnapshotRepository;
    private final ModelSettingRepository settingRepository;
    private final ModelChannelRepository channelRepository;
    private final AiModelRepository modelRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ModelRequestLogService(
            ModelRequestLogRepository requestLogRepository,
            ModelHealthStatRepository healthStatRepository,
            ModelQueueSnapshotRepository queueSnapshotRepository,
            ModelSettingRepository settingRepository,
            ModelChannelRepository channelRepository,
            AiModelRepository modelRepository,
            ObjectMapper objectMapper,
            Clock clock) {
        this.requestLogRepository = requestLogRepository;
        this.healthStatRepository = healthStatRepository;
        this.queueSnapshotRepository = queueSnapshotRepository;
        this.settingRepository = settingRepository;
        this.channelRepository = channelRepository;
        this.modelRepository = modelRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<RequestLogSummaryView> listLogs(
            String type, String provider, String model, Long before, int page, int size) {
        ModelPaging.of(page, size);
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        Specification<ModelRequestLogEntity> spec = (root, query, cb) -> cb.conjunction();
        if (StringUtils.hasText(type)) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("modelType"), type.trim()));
        }
        if (StringUtils.hasText(provider)) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("providerCode"), provider.trim()));
        }
        if (StringUtils.hasText(model)) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("modelCode"), model.trim()));
        }
        if (before != null) {
            spec = spec.and((root, query, cb) -> cb.lessThan(root.get("id"), before));
        }
        Page<ModelRequestLogEntity> result = requestLogRepository.findAll(spec, pageRequest);
        return new PageResult<>(result.stream().map(ModelRequestLogService::toSummaryView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public RequestLogDetailView getLog(long logId) {
        return toDetailView(requestLogRepository.findById(logId)
                .orElseThrow(() -> new NotFoundException("MODEL_REQUEST_LOG_NOT_FOUND", "Model request log was not found.")));
    }

    @Transactional
    public RequestLogDetailView recordLog(RecordLogCommand command) {
        RequestLogSettingsView settings = getSettings();
        if (!settings.enabled()) {
            throw new ConflictException("MODEL_REQUEST_LOG_DISABLED", "Model request logging is disabled.");
        }
        String modelCode = requireText(command.modelCode(), "INVALID_MODEL_CODE", "modelCode is required.");
        String modelType = requireText(command.modelType(), "INVALID_MODEL_TYPE", "modelType is required.");
        String operation = requireText(command.operation(), "INVALID_OPERATION", "operation is required.");
        String status = requireText(command.status(), "INVALID_STATUS", "status is required.");
        long elapsedMs = command.elapsedMs() == null ? 0L : command.elapsedMs();
        if (elapsedMs < 0) {
            throw new ValidationException("INVALID_ELAPSED_MS", "elapsedMs must not be negative.");
        }
        Instant now = clock.instant();
        Instant startedAt = command.startedAt() == null ? now : command.startedAt();
        ModelRequestLogEntity entity = new ModelRequestLogEntity();
        entity.setModelCode(modelCode);
        entity.setProviderCode(normalize(command.providerCode()));
        entity.setModelType(modelType);
        entity.setOperation(operation);
        entity.setTaskId(command.taskId());
        entity.setBusinessId(command.businessId());
        entity.setBusinessType(normalize(command.businessType()));
        entity.setStartedAt(startedAt);
        entity.setElapsedMs(elapsedMs);
        entity.setStatus(status);
        entity.setHttpStatus(command.httpStatus());
        entity.setErrorCode(normalize(command.errorCode()));
        entity.setRequestJson(truncate(settings.captureRequest() ? command.requestJson() : null, settings.maxBodyChars()));
        entity.setResponseJson(truncate(settings.captureResponse() ? command.responseJson() : null, settings.maxBodyChars()));
        entity.setCreatedAt(now);
        requestLogRepository.save(entity);
        updateHealthStat(entity, now);
        return toDetailView(entity);
    }

    @Transactional(readOnly = true)
    public RequestLogSettingsView getSettings() {
        ModelSettingEntity setting = settingRepository.findBySettingKey(SETTINGS_KEY).orElse(null);
        if (setting == null || !StringUtils.hasText(setting.getSettingValue())) {
            return defaultSettings();
        }
        try {
            return objectMapper.readValue(setting.getSettingValue(), RequestLogSettingsView.class);
        } catch (JacksonException exception) {
            return defaultSettings();
        }
    }

    @Transactional
    public RequestLogSettingsView saveSettings(RequestLogSettingsView settings) {
        if (settings.retentionDays() < 1 || settings.retentionDays() > 3650) {
            throw new ValidationException("INVALID_RETENTION_DAYS", "retentionDays must be between 1 and 3650.");
        }
        if (settings.maxBodyChars() < 0 || settings.maxBodyChars() > 1_000_000) {
            throw new ValidationException("INVALID_MAX_BODY_CHARS", "maxBodyChars must be between 0 and 1000000.");
        }
        try {
            String value = objectMapper.writeValueAsString(settings);
            ModelSettingEntity setting = settingRepository.findBySettingKey(SETTINGS_KEY).orElseGet(() -> {
                ModelSettingEntity created = new ModelSettingEntity();
                created.setSettingKey(SETTINGS_KEY);
                return created;
            });
            setting.setSettingValue(value);
            setting.setUpdatedAt(clock.instant());
            settingRepository.save(setting);
        } catch (JacksonException exception) {
            throw new ValidationException("INVALID_REQUEST_LOG_SETTINGS", "Settings cannot be serialized.");
        }
        return settings;
    }

    @Transactional(readOnly = true)
    public PageResult<HealthStatView> listHealthStats(
            String modelCode, String providerCode, Long fromEpochMs, Long toEpochMs, int page, int size) {
        ModelPaging.of(page, size);
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "bucketTime", "id"));
        Specification<ModelHealthStatEntity> spec = (root, query, cb) -> cb.conjunction();
        if (StringUtils.hasText(modelCode)) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("modelCode"), modelCode.trim()));
        }
        if (StringUtils.hasText(providerCode)) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("providerCode"), providerCode.trim()));
        }
        if (fromEpochMs != null) {
            Instant from = Instant.ofEpochMilli(fromEpochMs);
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("bucketTime"), from));
        }
        if (toEpochMs != null) {
            Instant to = Instant.ofEpochMilli(toEpochMs);
            spec = spec.and((root, query, cb) -> cb.lessThanOrEqualTo(root.get("bucketTime"), to));
        }
        Page<ModelHealthStatEntity> result = healthStatRepository.findAll(spec, pageRequest);
        return new PageResult<>(result.stream().map(ModelRequestLogService::toHealthView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional
    public HealthStatView ingestHealthStat(IngestHealthStatCommand command) {
        String modelCode = requireText(command.modelCode(), "INVALID_MODEL_CODE", "modelCode is required.");
        String providerCode = command.providerCode() == null ? "" : command.providerCode().trim();
        Instant bucketTime = command.bucketTime() == null ? bucketStart(clock.instant()) : bucketStart(command.bucketTime());
        Instant now = clock.instant();
        ModelHealthStatEntity stat = healthStatRepository.findByBucketTimeAndModelCode(bucketTime, modelCode)
                .orElseGet(() -> {
                    ModelHealthStatEntity created = new ModelHealthStatEntity();
                    created.setBucketTime(bucketTime);
                    created.setModelCode(modelCode);
                    created.setSuccessCount(0);
                    created.setFailCount(0);
                    created.setTotalLatencyMs(0L);
                    created.setCreatedAt(now);
                    return created;
                });
        stat.setProviderCode(providerCode);
        stat.setMediaType(normalize(command.mediaType()));
        stat.setSuccessCount(command.successCount() == null ? stat.getSuccessCount() : command.successCount());
        stat.setFailCount(command.failCount() == null ? stat.getFailCount() : command.failCount());
        stat.setTotalLatencyMs(command.totalLatencyMs() == null ? stat.getTotalLatencyMs() : command.totalLatencyMs());
        stat.setLastErrorMessage(normalize(command.lastErrorMessage()));
        stat.setLastErrorTime(command.lastErrorTime());
        stat.setUpdatedAt(now);
        return toHealthView(healthStatRepository.save(stat));
    }

    @Transactional
    public QueueSnapshotView saveQueueSnapshot(SaveQueueSnapshotCommand command) {
        if (command == null || command.groups() == null) {
            throw new ValidationException("INVALID_QUEUE_SNAPSHOT", "groups must be provided.");
        }
        Instant now = clock.instant();
        QueueSnapshotPayload payload = new QueueSnapshotPayload(
                command.totalRunning() == null ? 0 : command.totalRunning(),
                command.totalQueued() == null ? 0 : command.totalQueued(),
                command.totalCapacity() == null ? 0 : command.totalCapacity(),
                command.groups());
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (JacksonException exception) {
            throw new ValidationException("INVALID_QUEUE_SNAPSHOT", "Queue snapshot cannot be serialized.");
        }
        ModelQueueSnapshotEntity entity = new ModelQueueSnapshotEntity();
        entity.setSnapshotAt(now);
        entity.setPayloadJson(json);
        entity.setCreatedAt(now);
        queueSnapshotRepository.save(entity);
        return toQueueView(entity);
    }

    @Transactional(readOnly = true)
    public QueueSnapshotView latestQueueSnapshot() {
        return queueSnapshotRepository.findFirstByOrderByIdDesc()
                .map(this::toQueueView)
                .orElse(new QueueSnapshotView(null, null, 0, 0, 0, List.of(), null));
    }

    @Transactional(readOnly = true)
    public RouteHealthView routeHealth(String modelCode) {
        if (!StringUtils.hasText(modelCode) || modelCode.trim().length() > 160) {
            throw new ValidationException("INVALID_MODEL_CODE", "modelCode is invalid.");
        }
        String normalized = modelCode.trim();
        AiModelEntity model = modelRepository.findByModelCode(normalized)
                .orElseThrow(() -> new NotFoundException("MODEL_NOT_FOUND", "Model was not found."));
        List<ModelChannelEntity> channels = channelRepository.findByModelId(model.getId());
        int enabledChannels = (int) channels.stream().filter(ModelChannelEntity::isEnabled).count();
        List<ModelHealthStatEntity> stats = healthStatRepository.findByModelCode(normalized);
        long successCount = stats.stream().mapToLong(ModelHealthStatEntity::getSuccessCount).sum();
        long failCount = stats.stream().mapToLong(ModelHealthStatEntity::getFailCount).sum();
        long totalLatency = stats.stream().mapToLong(ModelHealthStatEntity::getTotalLatencyMs).sum();
        long total = successCount + failCount;
        BigDecimal rate = total == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(successCount).divide(BigDecimal.valueOf(total), 4, RoundingMode.HALF_UP);
        long averageLatency = successCount == 0 ? 0 : totalLatency / successCount;
        String status;
        if (total == 0) {
            status = "UNKNOWN";
        } else if (rate.compareTo(new BigDecimal("0.95")) >= 0) {
            status = "HEALTHY";
        } else if (rate.compareTo(new BigDecimal("0.80")) >= 0) {
            status = "DEGRADED";
        } else {
            status = "UNHEALTHY";
        }
        return new RouteHealthView(normalized, channels.size(), enabledChannels, successCount, failCount,
                rate.doubleValue(), averageLatency, status);
    }

    private void updateHealthStat(ModelRequestLogEntity log, Instant now) {
        Instant bucketTime = bucketStart(log.getStartedAt());
        ModelHealthStatEntity stat = healthStatRepository
                .findByBucketTimeAndModelCode(bucketTime, log.getModelCode())
                .orElseGet(() -> {
                    ModelHealthStatEntity created = new ModelHealthStatEntity();
                    created.setBucketTime(bucketTime);
                    created.setModelCode(log.getModelCode());
                    created.setSuccessCount(0);
                    created.setFailCount(0);
                    created.setTotalLatencyMs(0L);
                    created.setCreatedAt(now);
                    return created;
                });
        stat.setProviderCode(log.getProviderCode() == null ? "" : log.getProviderCode());
        stat.setMediaType(log.getModelType());
        boolean success = "SUCCESS".equalsIgnoreCase(log.getStatus());
        if (success) {
            stat.setSuccessCount(stat.getSuccessCount() + 1);
            stat.setTotalLatencyMs(stat.getTotalLatencyMs() + log.getElapsedMs());
        } else {
            stat.setFailCount(stat.getFailCount() + 1);
            stat.setLastErrorMessage(log.getErrorCode() == null ? log.getStatus() : log.getErrorCode());
            stat.setLastErrorTime(now);
        }
        stat.setUpdatedAt(now);
        healthStatRepository.save(stat);
    }

    private static Instant bucketStart(Instant instant) {
        long seconds = instant.getEpochSecond();
        return Instant.ofEpochSecond(seconds - Math.floorMod(seconds, 1800L));
    }

    private static String truncate(String value, int maxChars) {
        if (value == null) return null;
        if (value.length() <= maxChars) return value;
        return value.substring(0, maxChars);
    }

    private static String requireText(String value, String code, String message) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException(code, message);
        }
        return value.trim();
    }

    private static String normalize(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static RequestLogSettingsView defaultSettings() {
        return new RequestLogSettingsView(true, 30, 8192, true, true);
    }

    private static RequestLogSummaryView toSummaryView(ModelRequestLogEntity entity) {
        return new RequestLogSummaryView(entity.getId(), entity.getModelCode(), entity.getProviderCode(),
                entity.getModelType(), entity.getOperation(), entity.getTaskId(), entity.getBusinessId(),
                entity.getBusinessType(), entity.getStartedAt(), entity.getElapsedMs(), entity.getStatus(),
                entity.getHttpStatus(), entity.getErrorCode(), entity.getCreatedAt());
    }

    private static RequestLogDetailView toDetailView(ModelRequestLogEntity entity) {
        return new RequestLogDetailView(entity.getId(), entity.getModelCode(), entity.getProviderCode(),
                entity.getModelType(), entity.getOperation(), entity.getTaskId(), entity.getBusinessId(),
                entity.getBusinessType(), entity.getStartedAt(), entity.getElapsedMs(), entity.getStatus(),
                entity.getHttpStatus(), entity.getErrorCode(), entity.getRequestJson(), entity.getResponseJson(),
                entity.getCreatedAt());
    }

    private static HealthStatView toHealthView(ModelHealthStatEntity entity) {
        return new HealthStatView(entity.getId(), entity.getBucketTime(), entity.getProviderCode(),
                entity.getModelCode(), entity.getMediaType(), entity.getSuccessCount(), entity.getFailCount(),
                entity.getTotalLatencyMs(), entity.getLastErrorMessage(), entity.getLastErrorTime(), entity.getUpdatedAt());
    }

    private QueueSnapshotView toQueueView(ModelQueueSnapshotEntity entity) {
        QueueSnapshotPayload payload;
        try {
            payload = objectMapper.readValue(entity.getPayloadJson(), QueueSnapshotPayload.class);
        } catch (JacksonException exception) {
            payload = new QueueSnapshotPayload(0, 0, 0, List.of());
        }
        return new QueueSnapshotView(entity.getId(), entity.getSnapshotAt(), payload.totalRunning(),
                payload.totalQueued(), payload.totalCapacity(), payload.groups(), entity.getCreatedAt());
    }

    public record RequestLogSettingsView(boolean enabled, int retentionDays, int maxBodyChars,
                                         boolean captureRequest, boolean captureResponse) {
    }

    public record RequestLogSummaryView(long id, String modelCode, String providerCode, String modelType,
                                        String operation, Long taskId, Long businessId, String businessType,
                                        Instant startedAt, long elapsedMs, String status, Integer httpStatus,
                                        String errorCode, Instant createdAt) {
    }

    public record RequestLogDetailView(long id, String modelCode, String providerCode, String modelType,
                                       String operation, Long taskId, Long businessId, String businessType,
                                       Instant startedAt, long elapsedMs, String status, Integer httpStatus,
                                       String errorCode, String requestJson, String responseJson, Instant createdAt) {
    }

    public record HealthStatView(long id, Instant bucketTime, String providerCode, String modelCode,
                                 String mediaType, int successCount, int failCount, long totalLatencyMs,
                                 String lastErrorMessage, Instant lastErrorTime, Instant updatedAt) {
    }

    public record QueueGroup(String modelCode, int running, int queued, int capacity) {
    }

    public record QueueSnapshotView(Long id, Instant snapshotAt, int totalRunning, int totalQueued,
                                    int totalCapacity, List<QueueGroup> groups, Instant createdAt) {
    }

    public record RouteHealthView(String modelCode, int channelCount, int enabledChannels, long successCount,
                                  long failCount, double successRate, long averageLatencyMs, String status) {
    }

    public record RecordLogCommand(String modelCode, String providerCode, String modelType, String operation,
                                   Long taskId, Long businessId, String businessType, Instant startedAt,
                                   Long elapsedMs, String status, Integer httpStatus, String errorCode,
                                   String requestJson, String responseJson) {
    }

    public record IngestHealthStatCommand(Instant bucketTime, String providerCode, String modelCode,
                                          String mediaType, Integer successCount, Integer failCount,
                                          Long totalLatencyMs, String lastErrorMessage, Instant lastErrorTime) {
    }

    public record SaveQueueSnapshotCommand(Integer totalRunning, Integer totalQueued, Integer totalCapacity,
                                           List<QueueGroup> groups) {
    }

    public record QueueSnapshotPayload(int totalRunning, int totalQueued, int totalCapacity,
                                        List<QueueGroup> groups) {
    }
}
