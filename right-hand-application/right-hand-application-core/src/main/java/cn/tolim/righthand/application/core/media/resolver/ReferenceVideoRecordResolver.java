package cn.tolim.righthand.application.core.media.resolver;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.CanvasResource;
import cn.tolim.righthand.application.core.canvas.service.CanvasAccessService;
import cn.tolim.righthand.application.core.canvas.service.CanvasResourceService;
import cn.tolim.righthand.application.core.enums.GenTypeEnum;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.ReferenceVideoInput;
import cn.tolim.righthand.application.core.media.service.VerifiedMediaMetadataService;
import cn.tolim.righthand.application.core.media.util.ReferenceVideoTiming;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaResult;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaResultMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenRecordService;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReferenceVideoRecordResolver {
    private static final int RECORD_STATUS_SUCCEEDED = 1;
    private static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String DEL_FLAG_NORMAL = "0";
    private static final Set<String> VIDEO_GEN_TYPES = Set.of(
            GenTypeEnum.I2V.getValue(),
            GenTypeEnum.MULTI.getValue(),
            GenTypeEnum.EDGE.getValue(),
            GenTypeEnum.UPLOAD_VIDEO.getValue(),
            GenTypeEnum.COMPOSE.getValue());

    private final IRightHandGenRecordService genRecordService;
    private final RightHandMediaTaskMapper mediaTaskMapper;
    private final RightHandMediaResultMapper mediaResultMapper;
    private final MediaUrlResolver mediaUrlResolver;
    private final VerifiedMediaMetadataService verifiedMediaMetadataService;
    private final CanvasAccessService canvasAccessService;
    private final CanvasResourceService canvasResourceService;

    @Value("${right-hand.media.reference-video-resolve-max:50}")
    private int maxRecordsPerRequest = 50;

    public void resolveAndApply(MediaVideoGenerateRequest request, Long userId) {
        resolveAndApply(request, userId, false);
    }

    public void resolveAndApply(MediaVideoGenerateRequest request, Long userId, boolean allowProbe) {
        if (Objects.isNull(request)) {
            return;
        }
        request.setResolvedReferenceVideos(Collections.emptyList());
        if (CollectionUtil.isNotEmpty(request.getReferenceVideoResourceIds())) {
            if (CollectionUtil.isNotEmpty(request.getReferenceVideoRecordIds())) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.resolver.reference_video_record_resolver.1"));
            }
            List<ReferenceVideoInput> resolved = resolveCanvas(request, userId, allowProbe);
            canonicalizeOptions(request, resolved);
            request.setResolvedReferenceVideos(resolved);
            return;
        }
        if (CollectionUtil.isEmpty(request.getReferenceVideoRecordIds())) {
            return;
        }
        List<ReferenceVideoInput> resolved =
                resolve(request.getReferenceVideoRecordIds(), userId, request.getProjectId(), allowProbe);
        canonicalizeOptions(request, resolved);
        request.setResolvedReferenceVideos(resolved);
    }

    private List<ReferenceVideoInput> resolveCanvas(
            MediaVideoGenerateRequest request, Long userId, boolean allowProbe) {
        List<Long> ids = request.getReferenceVideoResourceIds();
        if (request.getWorkspaceId() == null
                || request.getProjectId() == null
                || userId == null
                || ids.size() > maxRecordsPerRequest) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.resolver.reference_video_record_resolver.2"));
        }
        var workspace = canvasAccessService.requireWorkspace(request.getWorkspaceId(), userId, "OWNER", "EDITOR");
        if (!Objects.equals(workspace.getProjectId(), request.getProjectId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.resolver.reference_video_record_resolver.3"));
        }
        List<CanvasResource> resources = canvasResourceService.requireResources(request.getWorkspaceId(), ids, userId);
        if (resources.size() != new LinkedHashSet<>(ids).size()) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.resolver.reference_video_record_resolver.4"));
        }
        List<ReferenceVideoInput> resolved = new ArrayList<>(resources.size());
        for (CanvasResource resource : resources) {
            if (!Objects.equals(resource.getProjectId(), request.getProjectId())
                    || !"VIDEO".equalsIgnoreCase(resource.getMediaType())
                    || !"ACTIVE".equals(resource.getStatus())
                    || !mediaUrlResolver.isSiteImageUrl(resource.getStorageUrl())) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.resolver.reference_video_record_resolver.4"));
            }
            String url = mediaUrlResolver.toFullUrl(resource.getStorageUrl());
            TrustedCanvasVideoMetadata persisted = trustedCanvasVideoMetadata(resource);
            Long durationMs = persisted.durationMs();
            Long sizeBytes = persisted.sizeBytes();
            Integer width = persisted.width();
            Integer height = persisted.height();
            BigDecimal fps = persisted.fps();
            String format = persisted.format();
            if (allowProbe) {
                var actual = verifiedMediaMetadataService.inspect(url, "video");
                durationMs = ReferenceVideoTiming.toDurationMillis(actual.durationSeconds());
                sizeBytes = actual.sizeBytes();
                width = actual.width();
                height = actual.height();
                fps = actual.fps();
                format = actual.format();
            }
            resolved.add(
                    new ReferenceVideoInput(resource.getId(), url, durationMs, sizeBytes, width, height, fps, format));
        }
        return List.copyOf(resolved);
    }

    private TrustedCanvasVideoMetadata trustedCanvasVideoMetadata(CanvasResource resource) {
        JSONObject metadata;
        try {
            metadata = StrUtil.isBlank(resource.getMetadataJson())
                    ? new JSONObject()
                    : JSON.parseObject(resource.getMetadataJson());
        } catch (RuntimeException invalid) {
            metadata = new JSONObject();
        }
        if (metadata == null) metadata = new JSONObject();
        Long durationMs =
                ReferenceVideoTiming.readDurationMillis(metadata.get("durationMs"), metadata.get("durationSeconds"));
        Integer width = positiveInteger(metadata.get("width"));
        Integer height = positiveInteger(metadata.get("height"));
        BigDecimal fps = positiveDecimal(metadata.get("fps"));
        Long sizeBytes = resource.getFileSize() != null && resource.getFileSize() > 0
                ? resource.getFileSize()
                : positiveLong(metadata.get("sizeBytes"));
        String format = normalizedVideoFormat(metadata.getString("format"), resource.getMimeType());
        return new TrustedCanvasVideoMetadata(durationMs, sizeBytes, width, height, fps, format);
    }

    private Long positiveLong(Object value) {
        BigDecimal decimal = positiveDecimal(value);
        if (decimal == null || decimal.stripTrailingZeros().scale() > 0) return null;
        try {
            return decimal.longValueExact();
        } catch (ArithmeticException invalid) {
            return null;
        }
    }

    private Integer positiveInteger(Object value) {
        Long parsed = positiveLong(value);
        if (parsed == null) return null;
        if (parsed > Integer.MAX_VALUE) return null;
        return parsed.intValue();
    }

    private BigDecimal positiveDecimal(Object value) {
        if (value == null) return null;
        try {
            BigDecimal parsed = new BigDecimal(String.valueOf(value));
            return parsed.signum() > 0 ? parsed : null;
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    private String normalizedVideoFormat(String configured, String mimeType) {
        String value = StrUtil.trim(configured);
        if (StrUtil.isBlank(value)
                && StrUtil.isNotBlank(mimeType)
                && mimeType.trim().toLowerCase(java.util.Locale.ROOT).startsWith("video/")) {
            value = mimeType.trim().substring("video/".length());
        }
        if (StrUtil.isBlank(value) || !value.matches("[A-Za-z0-9.+_-]{1,32}")) return null;
        return value.toLowerCase(java.util.Locale.ROOT);
    }

    private record TrustedCanvasVideoMetadata(
            Long durationMs, Long sizeBytes, Integer width, Integer height, BigDecimal fps, String format) {}

    public void resolveBackgroundImage(MediaVideoGenerateRequest request, Long userId) {
        if (request == null
                || request.getWorkspaceId() == null
                || request.getProjectId() == null
                || request.getBackgroundImageResourceId() == null
                || userId == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.resolver.reference_video_record_resolver.5"));
        }
        var workspace = canvasAccessService.requireWorkspace(request.getWorkspaceId(), userId, "OWNER", "EDITOR");
        if (!Objects.equals(workspace.getProjectId(), request.getProjectId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.resolver.reference_video_record_resolver.6"));
        }
        List<CanvasResource> resources = canvasResourceService.requireResources(
                request.getWorkspaceId(), List.of(request.getBackgroundImageResourceId()), userId);
        if (resources.size() != 1)
            throw new ServiceException(
                    Messages.get("error.application_core.media.resolver.reference_video_record_resolver.7"));
        CanvasResource resource = resources.get(0);
        if (!"IMAGE".equalsIgnoreCase(resource.getMediaType())
                || !"ACTIVE".equals(resource.getStatus())
                || !Objects.equals(resource.getProjectId(), request.getProjectId())
                || !mediaUrlResolver.isSiteImageUrl(resource.getStorageUrl())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.resolver.reference_video_record_resolver.7"));
        }
        request.setImageUrl(mediaUrlResolver.toFullUrl(resource.getStorageUrl()));
    }

    public List<ReferenceVideoInput> resolve(List<Long> recordIds, Long userId, Long projectId) {
        return resolve(recordIds, userId, projectId, true);
    }

    public List<ReferenceVideoInput> resolve(List<Long> recordIds, Long userId, Long projectId, boolean allowProbe) {
        if (CollectionUtil.isEmpty(recordIds)) {
            return Collections.emptyList();
        }
        if (Objects.isNull(userId) || userId <= 0 || Objects.isNull(projectId) || projectId <= 0) {
            log.info(Messages.get(
                    "log.application_core.media.resolver.reference_video_record_resolver.1", userId, projectId));
            throw new ServiceException(
                    Messages.get("error.application_core.media.resolver.reference_video_record_resolver.8"));
        }
        LinkedHashSet<Long> orderedIds = new LinkedHashSet<>();
        for (Long id : recordIds) {
            if (Objects.isNull(id) || id <= 0) {
                log.info(Messages.get("log.application_core.media.resolver.reference_video_record_resolver.2", id));
                throw new ServiceException(
                        Messages.get("error.application_core.media.resolver.reference_video_record_resolver.8"));
            }
            orderedIds.add(id);
        }
        if (maxRecordsPerRequest <= 0 || orderedIds.size() > maxRecordsPerRequest) {
            log.info(Messages.get(
                    "log.application_core.media.resolver.reference_video_record_resolver.3",
                    maxRecordsPerRequest,
                    orderedIds.size()));
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.configurable_async_video_provider_client.2"));
        }

        List<RightHandGenRecord> records = genRecordService.list(Wrappers.<RightHandGenRecord>lambdaQuery()
                .select(
                        RightHandGenRecord::getId,
                        RightHandGenRecord::getUserId,
                        RightHandGenRecord::getProjectId,
                        RightHandGenRecord::getGenType,
                        RightHandGenRecord::getFileUrl,
                        RightHandGenRecord::getStatus,
                        RightHandGenRecord::getDelFlag,
                        RightHandGenRecord::getBizSeq,
                        RightHandGenRecord::getTaskId)
                .in(RightHandGenRecord::getId, orderedIds));
        Map<Long, RightHandGenRecord> byId = new LinkedHashMap<>();
        for (RightHandGenRecord record : records) {
            byId.put(record.getId(), record);
        }
        List<Long> invalidIds = new ArrayList<>();
        for (Long id : orderedIds) {
            RightHandGenRecord record = byId.get(id);
            if (!isUsableRecord(record, userId, projectId)) {
                invalidIds.add(id);
            }
        }
        if (CollectionUtil.isNotEmpty(invalidIds)) {
            log.info(Messages.get(
                    "log.application_core.media.resolver.reference_video_record_resolver.4",
                    userId,
                    projectId,
                    invalidIds));
            throw new ServiceException(
                    Messages.get("error.application_core.media.resolver.reference_video_record_resolver.8"));
        }

        List<RightHandMediaTask> relatedTasks = loadRelatedTasks(records, userId, projectId);
        Map<Long, RightHandMediaResult> resultByTaskId = loadMediaResults(relatedTasks);
        List<ReferenceVideoInput> resolved = new ArrayList<>(orderedIds.size());
        Set<String> emittedUrls = new LinkedHashSet<>();
        for (Long id : orderedIds) {
            RightHandGenRecord record = byId.get(id);
            String fullUrl = resolveHttpUrl(record.getFileUrl());
            if (StrUtil.isBlank(fullUrl)) {
                log.info(Messages.get(
                        "log.application_core.media.resolver.reference_video_record_resolver.5", record.getId()));
                throw new ServiceException(
                        Messages.get("error.application_core.media.resolver.reference_video_record_resolver.8"));
            }
            TrustedMetadata metadata = resolveMetadata(record, fullUrl, relatedTasks, resultByTaskId, allowProbe);
            if (allowProbe && (Objects.isNull(metadata.durationMs) || metadata.durationMs <= 0)) {
                log.info(Messages.get(
                        "log.application_core.media.resolver.reference_video_record_resolver.6", record.getId()));
                throw new ServiceException(
                        Messages.get("error.application_core.media.resolver.reference_video_record_resolver.9"));
            }
            if (!emittedUrls.add(fullUrl)) {
                continue;
            }
            resolved.add(new ReferenceVideoInput(
                    record.getId(),
                    fullUrl,
                    metadata.durationMs,
                    metadata.fileSizeBytes,
                    metadata.width,
                    metadata.height,
                    metadata.fps,
                    StrUtil.trimToNull(metadata.format)));
        }
        return List.copyOf(resolved);
    }

    private void canonicalizeOptions(MediaVideoGenerateRequest request, List<ReferenceVideoInput> resolved) {
        Map<String, Object> options =
                request.getOptions() == null ? new LinkedHashMap<>() : new LinkedHashMap<>(request.getOptions());
        Set<String> resolvedUrls = new LinkedHashSet<>();
        for (ReferenceVideoInput input : resolved) {
            resolvedUrls.add(input.getVideoUrl());
        }
        Set<String> declaredUrls = new LinkedHashSet<>();
        for (String key : List.of(
                "featureVideoUrl",
                "referenceVideoUrl",
                "baseVideoUrl",
                "inputVideoUrl",
                "videoUrl",
                "video_url",
                "referenceVideos",
                "videos")) {
            addDeclaredUrls(declaredUrls, options.get(key));
        }
        if (declaredUrls.stream().anyMatch(value -> !resolvedUrls.contains(value))) {
            log.info(Messages.get(
                    "log.application_core.media.resolver.reference_video_record_resolver.7",
                    resolved.size(),
                    declaredUrls.size()));
            throw new ServiceException(
                    Messages.get("error.application_core.media.resolver.reference_video_record_resolver.10"));
        }
        for (String key : List.of(
                "featureVideoUrl",
                "referenceVideoUrl",
                "baseVideoUrl",
                "inputVideoUrl",
                "videoUrl",
                "video_url",
                "referenceVideos",
                "videos")) {
            options.remove(key);
        }
        options.put("referenceVideos", new ArrayList<>(resolvedUrls));
        ReferenceVideoTiming.applyToOptions(options, resolved);
        request.setOptions(options);
    }

    private void addDeclaredUrls(Set<String> target, Object value) {
        if (value instanceof List<?> values) {
            for (Object item : values) {
                addDeclaredUrls(target, item);
            }
            return;
        }
        if (value instanceof Map<?, ?> source) {
            for (String key : List.of("url", "videoUrl", "video_url", "fileUrl", "file_url")) {
                if (source.containsKey(key)) {
                    addDeclaredUrls(target, source.get(key));
                    return;
                }
            }
        }
        if (Objects.nonNull(value) && StrUtil.isNotBlank(String.valueOf(value))) {
            String declaredUrl = String.valueOf(value).trim();
            if (mediaUrlResolver.isSiteImageUrl(declaredUrl)) {
                declaredUrl = StrUtil.blankToDefault(mediaUrlResolver.toFullUrl(declaredUrl), declaredUrl);
            }
            target.add(declaredUrl);
        }
    }

    private boolean isUsableRecord(RightHandGenRecord record, Long userId, Long projectId) {
        return Objects.nonNull(record)
                && Objects.equals(userId, record.getUserId())
                && Objects.equals(projectId, record.getProjectId())
                && Objects.equals(RECORD_STATUS_SUCCEEDED, record.getStatus())
                && Objects.equals(DEL_FLAG_NORMAL, record.getDelFlag())
                && VIDEO_GEN_TYPES.contains(record.getGenType())
                && StrUtil.isNotBlank(record.getFileUrl());
    }

    private String resolveHttpUrl(String storedUrl) {
        if (!mediaUrlResolver.isSiteImageUrl(storedUrl)) {
            return null;
        }
        String fullUrl = StrUtil.trimToNull(mediaUrlResolver.toFullUrl(storedUrl));
        if (StrUtil.isBlank(fullUrl)) {
            return null;
        }
        String lower = fullUrl.toLowerCase(java.util.Locale.ROOT);
        return lower.startsWith("http://") || lower.startsWith("https://") ? fullUrl : null;
    }

    private List<RightHandMediaTask> loadRelatedTasks(List<RightHandGenRecord> records, Long userId, Long projectId) {
        Set<Long> recordIds = new LinkedHashSet<>();
        Set<Long> bizSeqs = new LinkedHashSet<>();
        Set<Long> localTaskIds = new LinkedHashSet<>();
        Set<String> providerTaskIds = new LinkedHashSet<>();
        for (RightHandGenRecord record : records) {
            recordIds.add(record.getId());
            if (Objects.nonNull(record.getBizSeq())) {
                bizSeqs.add(record.getBizSeq());
            }
            String taskId = StrUtil.trimToNull(record.getTaskId());
            if (StrUtil.isNotBlank(taskId)) {
                providerTaskIds.add(taskId);
                try {
                    localTaskIds.add(Long.valueOf(taskId));
                } catch (NumberFormatException ignore) {
                }
            }
        }
        Map<Long, RightHandMediaTask> tasks = new LinkedHashMap<>();
        addTasks(tasks, selectTasks(userId, projectId, "callback", recordIds, Collections.emptySet()));
        addTasks(tasks, selectTasks(userId, projectId, "biz", bizSeqs, Collections.emptySet()));
        addTasks(tasks, selectTasks(userId, projectId, "id", localTaskIds, Collections.emptySet()));
        addTasks(tasks, selectTasks(userId, projectId, "provider", Collections.emptySet(), providerTaskIds));
        return new ArrayList<>(tasks.values());
    }

    private List<RightHandMediaTask> selectTasks(
            Long userId, Long projectId, String key, Set<Long> longValues, Set<String> textValues) {
        if (CollectionUtil.isEmpty(longValues) && CollectionUtil.isEmpty(textValues)) {
            return Collections.emptyList();
        }
        var query = Wrappers.<RightHandMediaTask>lambdaQuery()
                .select(
                        RightHandMediaTask::getId,
                        RightHandMediaTask::getUserId,
                        RightHandMediaTask::getProjectId,
                        RightHandMediaTask::getStatus,
                        RightHandMediaTask::getOutputDurationSeconds,
                        RightHandMediaTask::getCallbackRecordId,
                        RightHandMediaTask::getBizTaskId,
                        RightHandMediaTask::getProviderTaskId,
                        RightHandMediaTask::getOssUrl)
                .eq(RightHandMediaTask::getUserId, userId)
                .eq(RightHandMediaTask::getProjectId, projectId)
                .eq(RightHandMediaTask::getStatus, TASK_STATUS_SUCCEEDED);
        switch (key) {
            case "callback" -> query.in(RightHandMediaTask::getCallbackRecordId, longValues);
            case "biz" -> query.in(RightHandMediaTask::getBizTaskId, longValues);
            case "id" -> query.in(RightHandMediaTask::getId, longValues);
            case "provider" -> query.in(RightHandMediaTask::getProviderTaskId, textValues);
            default -> throw new IllegalArgumentException("unsupported media task lookup");
        }
        return mediaTaskMapper.selectList(query);
    }

    private void addTasks(Map<Long, RightHandMediaTask> target, List<RightHandMediaTask> values) {
        for (RightHandMediaTask task : values) {
            target.putIfAbsent(task.getId(), task);
        }
    }

    private Map<Long, RightHandMediaResult> loadMediaResults(List<RightHandMediaTask> tasks) {
        if (CollectionUtil.isEmpty(tasks)) {
            return Collections.emptyMap();
        }
        List<Long> taskIds = tasks.stream()
                .map(RightHandMediaTask::getId)
                .filter(Objects::nonNull)
                .toList();
        List<RightHandMediaResult> results = mediaResultMapper.selectList(Wrappers.<RightHandMediaResult>lambdaQuery()
                .select(
                        RightHandMediaResult::getTaskId, RightHandMediaResult::getFileSize,
                        RightHandMediaResult::getDurationSeconds, RightHandMediaResult::getMimeType)
                .in(RightHandMediaResult::getTaskId, taskIds)
                .eq(RightHandMediaResult::getResultIndex, 0));
        Map<Long, RightHandMediaResult> result = new LinkedHashMap<>();
        for (RightHandMediaResult row : results) {
            result.putIfAbsent(row.getTaskId(), row);
        }
        return result;
    }

    private TrustedMetadata resolveMetadata(
            RightHandGenRecord record,
            String fullUrl,
            List<RightHandMediaTask> tasks,
            Map<Long, RightHandMediaResult> resultByTaskId,
            boolean allowProbe) {
        TrustedMetadata metadata = new TrustedMetadata();
        RightHandMediaTask related = findRelatedTask(record, tasks);
        if (Objects.nonNull(related)) {
            if (Objects.nonNull(related.getOutputDurationSeconds()) && related.getOutputDurationSeconds() > 0) {
                metadata.durationMs = Math.multiplyExact(related.getOutputDurationSeconds(), 1000L);
            }
            RightHandMediaResult result = resultByTaskId.get(related.getId());
            if (Objects.nonNull(result)) {
                if (Objects.isNull(metadata.durationMs)
                        && Objects.nonNull(result.getDurationSeconds())
                        && result.getDurationSeconds() > 0) {
                    metadata.durationMs = result.getDurationSeconds() * 1000L;
                }
                if (Objects.nonNull(result.getFileSize()) && result.getFileSize() > 0) {
                    metadata.fileSizeBytes = result.getFileSize();
                }
                metadata.format = formatFromMime(result.getMimeType());
            }
        }

        if (!allowProbe) {
            return metadata;
        }
        VerifiedMediaMetadataService.Metadata inspected = verifiedMediaMetadataService.inspect(fullUrl, "video");
        TrustedMetadata probed = new TrustedMetadata();
        probed.fileSizeBytes = inspected.sizeBytes() > 0 ? inspected.sizeBytes() : null;
        probed.durationMs = ReferenceVideoTiming.toDurationMillis(inspected.durationSeconds());
        probed.width = inspected.width() > 0 ? inspected.width() : null;
        probed.height = inspected.height() > 0 ? inspected.height() : null;
        probed.fps = inspected.fps() != null && inspected.fps().signum() > 0 ? inspected.fps() : null;
        probed.format = StrUtil.trimToNull(inspected.format());
        metadata.merge(probed);
        return metadata;
    }

    private RightHandMediaTask findRelatedTask(RightHandGenRecord record, List<RightHandMediaTask> tasks) {
        String recordTaskId = StrUtil.trimToNull(record.getTaskId());
        for (RightHandMediaTask task : tasks) {
            if (Objects.equals(record.getId(), task.getCallbackRecordId())
                    || (Objects.nonNull(record.getBizSeq()) && Objects.equals(record.getBizSeq(), task.getBizTaskId()))
                    || (Objects.nonNull(recordTaskId)
                            && Objects.nonNull(task.getId())
                            && Objects.equals(recordTaskId, String.valueOf(task.getId())))
                    || (Objects.nonNull(recordTaskId)
                            && Objects.equals(recordTaskId, StrUtil.trimToNull(task.getProviderTaskId())))) {
                return task;
            }
        }
        return null;
    }

    private String formatFromMime(String mimeType) {
        if (StrUtil.isBlank(mimeType) || !mimeType.contains("/")) {
            return null;
        }
        String subtype = StrUtil.trimToNull(mimeType.substring(mimeType.indexOf('/') + 1));
        return "quicktime".equalsIgnoreCase(subtype) ? "mov" : subtype;
    }

    private static final class TrustedMetadata {
        private Long durationMs;
        private Long fileSizeBytes;
        private Integer width;
        private Integer height;
        private BigDecimal fps;
        private String format;

        private void merge(TrustedMetadata value) {
            if (Objects.isNull(value)) {
                return;
            }
            if (Objects.nonNull(value.durationMs)) {
                durationMs = value.durationMs;
            }
            if (Objects.nonNull(value.fileSizeBytes)) {
                fileSizeBytes = value.fileSizeBytes;
            }
            if (Objects.nonNull(value.width)) {
                width = value.width;
            }
            if (Objects.nonNull(value.height)) {
                height = value.height;
            }
            if (Objects.nonNull(value.fps)) {
                fps = value.fps;
            }
            if (StrUtil.isNotBlank(value.format)) {
                format = value.format;
            }
        }
    }
}
