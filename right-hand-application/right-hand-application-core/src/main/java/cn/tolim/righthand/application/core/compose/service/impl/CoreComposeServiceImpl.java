package cn.tolim.righthand.application.core.compose.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.compose.ComposeConstants;
import cn.tolim.righthand.application.core.compose.config.MpsConfigManager;
import cn.tolim.righthand.application.core.compose.config.MpsProperties;
import cn.tolim.righthand.application.core.compose.domain.ComposeBillingSnapshot;
import cn.tolim.righthand.application.core.compose.domain.ComposeCommand;
import cn.tolim.righthand.application.core.compose.domain.ComposeFileInfo;
import cn.tolim.righthand.application.core.compose.domain.ComposeFrameSize;
import cn.tolim.righthand.application.core.compose.domain.ComposeGroup;
import cn.tolim.righthand.application.core.compose.domain.ComposeJobPlan;
import cn.tolim.righthand.application.core.compose.domain.ComposeStorageSnapshot;
import cn.tolim.righthand.application.core.compose.domain.ComposeSubmitResult;
import cn.tolim.righthand.application.core.compose.domain.ComposeTrackItem;
import cn.tolim.righthand.application.core.compose.domain.ComposeTrackItemType;
import cn.tolim.righthand.application.core.compose.domain.ComposeTracks;
import cn.tolim.righthand.application.core.compose.domain.TimedSubtitleCue;
import cn.tolim.righthand.application.core.compose.service.ComposeBillingService;
import cn.tolim.righthand.application.core.compose.service.ComposeUrlNormalizer;
import cn.tolim.righthand.application.core.compose.service.CoreComposeService;
import cn.tolim.righthand.application.core.compose.util.SubtitleScreenSplitter;
import cn.tolim.righthand.application.core.media.enums.DispatchMode;
import cn.tolim.righthand.application.core.media.enums.MediaBillingStatus;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.media.util.MediaTaskPayloadSanitizer;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.voice.util.DialogueSubtitleFormatter;
import cn.tolim.righthand.communal.integration.oss.config.OssConfigManager;
import cn.tolim.righthand.communal.integration.oss.properties.OssProperties;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import jakarta.annotation.PostConstruct;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor(onConstructor_ = @org.springframework.beans.factory.annotation.Autowired)
public class CoreComposeServiceImpl implements CoreComposeService {

    private static final String MEDIA_TYPE_COMPOSE = "COMPOSE";

    private static final String ALIGN_AUDIO = "AUDIO";

    private static final double EPS = 0.001;

    private static final double BGM_VOLUME = 0.3;

    private static final String DEFAULT_RESOLUTION = "FHD";

    private static final long MAX_OUTPUT_SECONDS = 60L * 60L;

    private static final Set<String> VALID_RESOLUTIONS = Set.of("SD", "HD", "FHD", "2K", "4K");

    private static final int MAX_LOOP_FILL_ITEMS = 200;

    private final RightHandMediaTaskMapper rightHandMediaTaskMapper;

    private final ComposeUrlNormalizer composeUrlNormalizer;

    private final ComposeBillingService composeBillingService;

    private final MpsConfigManager mpsConfigManager;

    private final OssConfigManager ossConfigManager;
    private final cn.tolim.righthand.communal.tencent.TencentMediaCosConfigManager mediaCosConfigManager;

    private final IMediaGenerationService mediaGenerationService;

    private final TransactionTemplate transactionTemplate;

    private TransactionTemplate requiresNewTxTemplate;

    CoreComposeServiceImpl(
            RightHandMediaTaskMapper rightHandMediaTaskMapper,
            ComposeUrlNormalizer composeUrlNormalizer,
            ComposeBillingService composeBillingService,
            MpsConfigManager mpsConfigManager,
            IMediaGenerationService mediaGenerationService,
            TransactionTemplate transactionTemplate) {
        this(
                rightHandMediaTaskMapper,
                composeUrlNormalizer,
                composeBillingService,
                mpsConfigManager,
                null,
                null,
                mediaGenerationService,
                transactionTemplate);
    }

    @PostConstruct
    void initShortTxTemplate() {
        this.requiresNewTxTemplate = new TransactionTemplate(transactionTemplate.getTransactionManager());
        this.requiresNewTxTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public RightHandMediaTask prepare(ComposeCommand source, Long taskId) {
        if (source == null || source.getUserId() == null || source.getUserId() <= 0 || taskId == null || taskId <= 0) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.1"));
        }
        ComposeCommand command = JSON.parseObject(JSON.toJSONString(source), ComposeCommand.class);
        validate(command);
        MpsProperties media = mpsConfigManager.getMpsProperties();
        OssProperties storage = ossConfigManager == null ? null : ossConfigManager.getOssProperties();
        validateRuntimeConfig(media, storage);
        MediaTaskPayloadSanitizer.serializeRequest(command);
        normalizeCommandUrls(command);
        if (MpsConfigManager.MODE_ALIYUN_IMS.equals(media.getProcessMode())) {
            validateAliyunInputOwnership(command, storage);
        }
        long seconds = estimateSeconds(command);
        String resolution = resolveResolution(command.getResolution(), media.getOutputResolution());
        ComposeBillingSnapshot pricing = composeBillingService.quote(seconds, resolution);
        RightHandMediaTask task = buildTask(command, resolution, seconds, null, pricing, media.getProcessMode());
        task.setId(taskId);
        task.setBillingStatus(MediaBillingStatus.INIT.name());
        task.setFrozenAmount(BigDecimal.ZERO);
        task.setRequestJson(MediaTaskPayloadSanitizer.serializeRequest(
                assembleComposeRequest(command, buildTracks(command), resolution, taskId, media, storage)));
        return task;
    }

    @Override
    public ComposeSubmitResult compose(ComposeCommand command) {
        validate(command);
        MpsProperties mediaConfig = mpsConfigManager.getMpsProperties();
        OssProperties storageConfig = ossConfigManager == null ? null : ossConfigManager.getOssProperties();
        validateRuntimeConfig(mediaConfig, storageConfig);
        MediaTaskPayloadSanitizer.serializeRequest(command);
        normalizeCommandUrls(command);
        if (MpsConfigManager.MODE_ALIYUN_IMS.equals(mediaConfig.getProcessMode())) {
            validateAliyunInputOwnership(command, storageConfig);
        }
        long estimatedSeconds = estimateSeconds(command);
        if (estimatedSeconds > MAX_OUTPUT_SECONDS) {
            log.error(Messages.get(
                    "log.application_core.compose.service.impl.core_compose_service_impl.1",
                    estimatedSeconds,
                    MAX_OUTPUT_SECONDS));
            throw new RuntimeException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.13"));
        }
        String resolution = resolveResolution(command.getResolution(), mediaConfig.getOutputResolution());
        ComposeTracks tracks = buildTracks(command);
        String traceId = "compose_" + IdUtil.fastSimpleUUID();
        ComposeBillingSnapshot snapshot =
                composeBillingService.freeze(command.getUserId(), estimatedSeconds, resolution, traceId);
        RightHandMediaTask task =
                buildTask(command, resolution, estimatedSeconds, traceId, snapshot, mediaConfig.getProcessMode());
        try {
            requiresNewTxTemplate.executeWithoutResult(s -> {
                rightHandMediaTaskMapper.insert(task);
                Map<String, Object> composeRequest =
                        assembleComposeRequest(command, tracks, resolution, task.getId(), mediaConfig, storageConfig);
                task.setRequestJson(MediaTaskPayloadSanitizer.serializeRequest(composeRequest));
                task.setUpdateTime(new Date());
                rightHandMediaTaskMapper.updateById(task);
            });
        } catch (Exception persistEx) {
            log.error(
                    Messages.get(
                            "log.application_core.compose.service.impl.core_compose_service_impl.2",
                            traceId,
                            command.getComposeBatchId()),
                    persistEx);
            refundFrozenQuietly(command.getUserId(), snapshot, traceId);
            throw persistEx;
        }
        log.info(Messages.get(
                "log.application_core.compose.service.impl.core_compose_service_impl.3",
                task.getId(),
                command.getComposeBatchId(),
                estimatedSeconds,
                resolution));

        mediaGenerationService.submitComposeTaskAsync(task.getId());

        ComposeSubmitResult result = new ComposeSubmitResult();
        result.setMediaTaskId(task.getId());
        result.setProviderTaskId(task.getProviderTaskId());
        result.setEstimatedSeconds(estimatedSeconds);
        return result;
    }

    private void refundFrozenQuietly(Long userId, ComposeBillingSnapshot snapshot, String traceId) {
        try {
            composeBillingService.refund(userId, snapshot, traceId);
        } catch (Exception refundEx) {
            log.error(
                    Messages.get(
                            "log.application_core.compose.service.impl.core_compose_service_impl.4", userId, traceId),
                    refundEx);
        }
    }

    @Override
    public ComposeTracks buildTracks(ComposeCommand command) {
        ComposeTracks tracks = new ComposeTracks();
        List<ComposeFileInfo> fileInfos = tracks.getFileInfos();
        Map<String, String> fileIdByUrl = new LinkedHashMap<>();
        double cursor = 0.0;
        boolean hasGroupBgm = false;
        int subtitleMaxChars = mpsConfigManager.getMpsProperties().getSubtitleMaxChars();

        for (ComposeGroup group : command.getGroups()) {
            double segVideoDur = sumDurations(group.getVideoDurations());
            double segAudioDur = sumDurations(group.getAudioDurations());
            double segDur = resolveSegDuration(command.getAlignStrategy(), segVideoDur, segAudioDur);

            List<String> videoUrls = group.getVideoUrls();
            for (int i = 0; i < videoUrls.size(); i++) {
                String fileId = registerFile(fileInfos, fileIdByUrl, videoUrls.get(i));
                ComposeTrackItem item = new ComposeTrackItem();
                item.setType(ComposeTrackItemType.VIDEO);
                item.setFileId(fileId);
                item.setDuration(durationAt(group.getVideoDurations(), i));
                tracks.getVideoItems().add(item);
            }
            double videoGap = segDur - segVideoDur;
            if (videoGap > EPS && CollectionUtil.isNotEmpty(videoUrls)) {
                appendLoopFillItems(tracks, fileInfos, fileIdByUrl, group, videoGap);
            }

            if (CollectionUtil.isNotEmpty(group.getAudioUrls())) {
                List<String> audioUrls = group.getAudioUrls();
                boolean durationsTrusted = true;
                for (int i = 0; i < audioUrls.size(); i++) {
                    String fileId = registerFile(fileInfos, fileIdByUrl, audioUrls.get(i));
                    ComposeTrackItem item = new ComposeTrackItem();
                    item.setType(ComposeTrackItemType.AUDIO);
                    item.setFileId(fileId);
                    Double audioDur = durationAt(group.getAudioDurations(), i);
                    item.setDuration(audioDur);
                    if (Objects.isNull(audioDur)) {
                        durationsTrusted = false;
                    }
                    tracks.getAudioItems().add(item);
                }
                double gap = segDur - segAudioDur;
                if (durationsTrusted && gap > EPS) {
                    tracks.getAudioItems().add(emptyItem(gap));
                } else if (!durationsTrusted) {
                    log.warn(Messages.get(
                            "log.application_core.compose.service.impl.core_compose_service_impl.5",
                            command.getComposeBatchId()));
                }
            } else {
                tracks.getAudioItems().add(emptyItem(segDur));
            }

            if (CollectionUtil.isNotEmpty(group.getSubtitleCues())) {
                appendTimedSubtitleItems(tracks, group.getSubtitleCues(), cursor, segDur, subtitleMaxChars);
            } else if (StrUtil.isNotBlank(group.getSubtitle())) {
                appendSubtitleItems(tracks, group.getSubtitle(), cursor, segDur, segAudioDur, subtitleMaxChars);
            }

            if (StrUtil.isBlank(command.getGlobalBgmUrl())) {
                if (StrUtil.isNotBlank(group.getBgmUrl())) {
                    String fileId = registerFile(fileInfos, fileIdByUrl, group.getBgmUrl());
                    ComposeTrackItem bgm = new ComposeTrackItem();
                    bgm.setType(ComposeTrackItemType.AUDIO);
                    bgm.setFileId(fileId);
                    bgm.setDuration(segDur);
                    tracks.getBgmItems().add(bgm);
                    hasGroupBgm = true;
                } else {
                    tracks.getBgmItems().add(emptyItem(segDur));
                }
            }

            cursor += segDur;
        }

        double totalDur = cursor;
        tracks.setTotalDuration(totalDur);

        if (StrUtil.isNotBlank(command.getGlobalBgmUrl())) {
            tracks.getBgmItems().clear();
            String fileId = registerFile(fileInfos, fileIdByUrl, command.getGlobalBgmUrl());
            ComposeTrackItem bgm = new ComposeTrackItem();
            bgm.setType(ComposeTrackItemType.AUDIO);
            bgm.setFileId(fileId);
            bgm.setStart(0.0);
            bgm.setDuration(totalDur);
            bgm.setVolume(BGM_VOLUME);
            bgm.setFade(true);
            tracks.getBgmItems().add(bgm);
        } else if (!hasGroupBgm) {
            tracks.getBgmItems().clear();
        }
        if (Boolean.FALSE.equals(command.getSourceAudioEnabled())) {
            tracks.getVideoItems().forEach(item -> item.setVolume(0D));
        }
        return tracks;
    }

    private void appendLoopFillItems(
            ComposeTracks tracks,
            List<ComposeFileInfo> fileInfos,
            Map<String, String> fileIdByUrl,
            ComposeGroup group,
            double gap) {
        List<String> videoUrls = group.getVideoUrls();
        double remaining = gap;
        int loopIndex = 0;
        while (remaining > EPS && loopIndex < MAX_LOOP_FILL_ITEMS) {
            int clipIndex = loopIndex % videoUrls.size();
            Double clipDuration = durationAt(group.getVideoDurations(), clipIndex);
            if (Objects.isNull(clipDuration) || clipDuration <= EPS) {
                log.warn(Messages.get(
                        "log.application_core.compose.service.impl.core_compose_service_impl.6", clipIndex));
                return;
            }
            String fileId = registerFile(fileInfos, fileIdByUrl, videoUrls.get(clipIndex));
            double take = Math.min(clipDuration, remaining);
            ComposeTrackItem item = new ComposeTrackItem();
            item.setType(ComposeTrackItemType.VIDEO);
            item.setFileId(fileId);
            item.setDuration(take);
            if (take < clipDuration - EPS) {
                item.setSourceStartSeconds(0.0);
                item.setSourceEndSeconds(take);
                item.setTrackDurationSeconds(take);
            }
            tracks.getVideoItems().add(item);
            remaining -= take;
            loopIndex++;
        }
        if (remaining > EPS) {
            log.warn(Messages.get(
                    "log.application_core.compose.service.impl.core_compose_service_impl.7",
                    remaining,
                    MAX_LOOP_FILL_ITEMS));
        }
    }

    private void appendSubtitleItems(
            ComposeTracks tracks,
            String subtitle,
            double segStart,
            double segDuration,
            double voiceDuration,
            int maxChars) {
        List<String> screens = splitDisplaySubtitle(subtitle, maxChars);
        if (CollectionUtil.isEmpty(screens)) {
            return;
        }
        double window = voiceDuration > EPS ? Math.min(voiceDuration, segDuration) : segDuration;
        if (window <= EPS) {
            return;
        }
        int totalChars = 0;
        for (String screen : screens) {
            totalChars += SubtitleScreenSplitter.charCount(screen);
        }
        if (totalChars <= 0) {
            return;
        }
        double elapsed = 0.0;
        for (int i = 0; i < screens.size(); i++) {
            String screen = screens.get(i);
            double duration = i == screens.size() - 1
                    ? window - elapsed
                    : window * SubtitleScreenSplitter.charCount(screen) / totalChars;
            if (duration <= EPS) {
                continue;
            }
            ComposeTrackItem item = new ComposeTrackItem();
            item.setType(ComposeTrackItemType.SUBTITLE);
            item.setSubtitleText(screen);
            item.setStart(segStart + elapsed);
            item.setDuration(duration);
            tracks.getSubtitleItems().add(item);
            elapsed += duration;
        }
    }

    private List<String> splitDisplaySubtitle(String subtitle, int maxChars) {
        String formatted = DialogueSubtitleFormatter.format(subtitle);
        if (StrUtil.isBlank(formatted)) {
            return List.of();
        }
        List<String> screens = new ArrayList<>();
        for (String line : formatted.split("\\R")) {
            int separator = line.indexOf('：');
            String body = separator > 0 ? line.substring(separator + 1) : line;
            for (String bodyScreen : SubtitleScreenSplitter.split(body, maxChars)) {
                String display = DialogueSubtitleFormatter.sanitizeSpokenText(bodyScreen);
                if (StrUtil.isNotBlank(display)) {
                    screens.add(display);
                }
            }
        }
        return screens;
    }

    private void appendTimedSubtitleItems(
            ComposeTracks tracks, List<TimedSubtitleCue> cues, double segStart, double segDuration, int maxChars) {
        List<TimedSubtitleCue> ordered = cues.stream()
                .filter(Objects::nonNull)
                .sorted(java.util.Comparator.comparing(cue -> Objects.requireNonNullElse(cue.getStartSeconds(), 0D)))
                .toList();
        for (TimedSubtitleCue cue : ordered) {
            double relativeStart = Math.max(Objects.requireNonNullElse(cue.getStartSeconds(), 0D), 0D);
            double relativeEnd = Math.min(Objects.requireNonNullElse(cue.getEndSeconds(), relativeStart), segDuration);
            if (relativeStart >= segDuration || relativeEnd - relativeStart <= EPS) {
                continue;
            }
            String body = DialogueSubtitleFormatter.sanitizeSpokenText(cue.getText());
            if (StrUtil.isBlank(body)) {
                continue;
            }
            List<String> screens = SubtitleScreenSplitter.split(body, maxChars);
            if (CollectionUtil.isEmpty(screens)) {
                continue;
            }
            int totalChars =
                    screens.stream().mapToInt(SubtitleScreenSplitter::charCount).sum();
            double cueDuration = relativeEnd - relativeStart;
            double elapsed = 0D;
            for (int i = 0; i < screens.size(); i++) {
                String screen = screens.get(i);
                double duration = i == screens.size() - 1
                        ? cueDuration - elapsed
                        : cueDuration * SubtitleScreenSplitter.charCount(screen) / totalChars;
                if (duration <= EPS) {
                    continue;
                }
                ComposeTrackItem item = new ComposeTrackItem();
                item.setType(ComposeTrackItemType.SUBTITLE);
                item.setSubtitleText(screen);
                item.setStart(segStart + relativeStart + elapsed);
                item.setDuration(duration);
                tracks.getSubtitleItems().add(item);
                elapsed += duration;
            }
        }
    }

    private void validate(ComposeCommand command) {
        if (Objects.isNull(command) || CollectionUtil.isEmpty(command.getGroups())) {
            log.error(Messages.get("log.application_core.compose.service.impl.core_compose_service_impl.8"));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.2"));
        }
        for (ComposeGroup group : command.getGroups()) {
            if (Objects.isNull(group) || CollectionUtil.isEmpty(group.getVideoUrls())) {
                log.error(Messages.get("log.application_core.compose.service.impl.core_compose_service_impl.9"));
                throw new RuntimeException(
                        Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.2"));
            }
        }
        String resolution = command.getResolution();
        if (StrUtil.isNotBlank(resolution)
                && !VALID_RESOLUTIONS.contains(resolution.trim().toUpperCase())) {
            log.error(
                    Messages.get("log.application_core.compose.service.impl.core_compose_service_impl.10", resolution));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.2"));
        }
    }

    private void validateRuntimeConfig(MpsProperties media, OssProperties storage) {
        if (media == null || !Boolean.TRUE.equals(media.getEnabled())) {
            log.error(Messages.get("log.application_core.compose.service.impl.core_compose_service_impl.11"));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.3"));
        }
        if (storage == null || !Boolean.TRUE.equals(storage.getEnabled())) {
            log.error(Messages.get("log.application_core.compose.service.impl.core_compose_service_impl.12"));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.4"));
        }
        String resourceDomain = storage.getResourceAccessDomain();
        if (StrUtil.isBlank(resourceDomain) || !StrUtil.startWithAnyIgnoreCase(resourceDomain, "http://", "https://")) {
            log.error(Messages.get("log.application_core.compose.service.impl.core_compose_service_impl.13"));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.5"));
        }
        String mode = media.getProcessMode();
        if (MpsConfigManager.MODE_TENCENT_MPS.equals(mode)) {
            if (StrUtil.hasBlank(media.getSecretId(), media.getSecretKey(), media.getRegion())) {
                log.error(Messages.get("log.application_core.compose.service.impl.core_compose_service_impl.14"));
                throw new RuntimeException(
                        Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.6"));
            }
            var processingCos = mediaCosConfigManager == null ? null : mediaCosConfigManager.forMps();
            if (processingCos == null
                    || !processingCos.configured()
                    || !StrUtil.equalsIgnoreCase(media.getRegion(), processingCos.region())) {
                log.error(Messages.get(
                        "log.application_core.compose.service.impl.core_compose_service_impl.15", media.getRegion()));
                throw new RuntimeException(
                        Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.7"));
            }
            return;
        }
        if (MpsConfigManager.MODE_ALIYUN_IMS.equals(mode)) {
            if (StrUtil.hasBlank(
                    media.getAliyunAccessKeyId(), media.getAliyunAccessKeySecret(), media.getAliyunRegion())) {
                log.error(Messages.get("log.application_core.compose.service.impl.core_compose_service_impl.16"));
                throw new RuntimeException(
                        Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.6"));
            }
            String ossRegion = resolveOssRegion(storage.getEndpoint());
            if (!"oss".equalsIgnoreCase(storage.getUploadMode())
                    || !StrUtil.equalsIgnoreCase(media.getAliyunRegion(), ossRegion)) {
                log.error(Messages.get(
                        "log.application_core.compose.service.impl.core_compose_service_impl.17",
                        media.getAliyunRegion(),
                        ossRegion,
                        storage.getUploadMode()));
                throw new RuntimeException(
                        Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.7"));
            }
            return;
        }
        if (!MpsConfigManager.MODE_LOCAL_FFMPEG.equals(mode)) {
            log.error(Messages.get("log.application_core.compose.service.impl.core_compose_service_impl.18", mode));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.8"));
        }
        if (StrUtil.hasBlank(media.getFfmpegPath(), media.getFfprobePath())) {
            log.error(Messages.get("log.application_core.compose.service.impl.core_compose_service_impl.19"));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.6"));
        }
    }

    private void normalizeCommandUrls(ComposeCommand command) {
        Map<String, String> normalizedCache = new HashMap<>();
        if (StrUtil.isNotBlank(command.getGlobalBgmUrl())) {
            command.setGlobalBgmUrl(
                    normalizeCached(command.getGlobalBgmUrl(), ComposeConstants.MATERIAL_LABEL_BGM, normalizedCache));
        }
        for (ComposeGroup group : command.getGroups()) {
            group.setVideoUrls(
                    normalizeList(group.getVideoUrls(), ComposeConstants.MATERIAL_LABEL_VIDEO, normalizedCache));
            group.setAudioUrls(
                    normalizeList(group.getAudioUrls(), ComposeConstants.MATERIAL_LABEL_AUDIO, normalizedCache));
            if (StrUtil.isNotBlank(group.getBgmUrl())) {
                group.setBgmUrl(
                        normalizeCached(group.getBgmUrl(), ComposeConstants.MATERIAL_LABEL_BGM, normalizedCache));
            }
        }
    }

    private void validateAliyunInputOwnership(ComposeCommand command, OssProperties storage) {
        List<String> urls = new ArrayList<>();
        if (StrUtil.isNotBlank(command.getGlobalBgmUrl())) {
            urls.add(command.getGlobalBgmUrl());
        }
        for (ComposeGroup group : command.getGroups()) {
            if (CollectionUtil.isNotEmpty(group.getVideoUrls())) {
                urls.addAll(group.getVideoUrls());
            }
            if (CollectionUtil.isNotEmpty(group.getAudioUrls())) {
                urls.addAll(group.getAudioUrls());
            }
            if (StrUtil.isNotBlank(group.getBgmUrl())) {
                urls.add(group.getBgmUrl());
            }
        }
        for (String url : urls) {
            if (!isOwnedOssResource(url, storage)) {
                log.error(Messages.get("log.application_core.compose.service.impl.core_compose_service_impl.20", url));
                throw new RuntimeException(
                        Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.9"));
            }
        }
    }

    private boolean isOwnedOssResource(String url, OssProperties storage) {
        if (StrUtil.isBlank(url) || storage == null || !"oss".equalsIgnoreCase(storage.getUploadMode())) {
            return false;
        }
        if (url.startsWith("/")) {
            return isSafeObjectPath(url);
        }
        try {
            java.net.URI uri = java.net.URI.create(url);
            String resourceHost = java.net
                    .URI
                    .create(storage.getEffectiveResourceAccessDomain())
                    .getHost();
            String endpoint = StrUtil.removeSuffix(
                            StrUtil.blankToDefault(storage.getEndpoint(), "").replaceFirst("(?i)^https?://", ""), "/")
                    .toLowerCase(java.util.Locale.ROOT);
            String publicEndpoint = endpoint.replace("-internal", "").replace("-intranet", "");
            String host = uri.getHost();
            return StrUtil.equalsIgnoreCase(host, resourceHost)
                    || StrUtil.equalsIgnoreCase(host, storage.getBucketName() + "." + endpoint)
                    || StrUtil.equalsIgnoreCase(host, storage.getBucketName() + "." + publicEndpoint);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isSafeObjectPath(String value) {
        return StrUtil.isNotBlank(value)
                && !value.contains("..")
                && !value.contains("\\")
                && !value.contains("?")
                && !value.contains("#")
                && value.chars().noneMatch(Character::isISOControl);
    }

    private String normalizeCached(String url, String label, Map<String, String> cache) {
        String cached = cache.get(url);
        if (Objects.nonNull(cached)) {
            return cached;
        }
        String normalized = composeUrlNormalizer.normalizeAndValidate(url, label);
        cache.put(url, normalized);
        return normalized;
    }

    private List<String> normalizeList(List<String> urls, String label, Map<String, String> cache) {
        if (CollectionUtil.isEmpty(urls)) {
            return urls;
        }
        List<String> result = new ArrayList<>(urls.size());
        for (String url : urls) {
            result.add(normalizeCached(url, label, cache));
        }
        return result;
    }

    private long estimateSeconds(ComposeCommand command) {
        double total = 0.0;
        for (ComposeGroup group : command.getGroups()) {
            double segVideoDur = sumDurations(group.getVideoDurations());
            double segAudioDur = sumDurations(group.getAudioDurations());
            total += resolveSegDuration(command.getAlignStrategy(), segVideoDur, segAudioDur);
        }
        return (long) Math.ceil(total);
    }

    private String resolveResolution(String resolution, String configuredDefault) {
        if (StrUtil.isBlank(resolution)) {
            String fallback = StrUtil.blankToDefault(configuredDefault, DEFAULT_RESOLUTION)
                    .trim()
                    .toUpperCase();
            return VALID_RESOLUTIONS.contains(fallback) ? fallback : DEFAULT_RESOLUTION;
        }
        return resolution.trim().toUpperCase();
    }

    private double resolveSegDuration(String strategy, double videoSeconds, double audioSeconds) {
        if (ALIGN_AUDIO.equalsIgnoreCase(strategy)) {
            return Math.max(videoSeconds, audioSeconds);
        }
        return videoSeconds;
    }

    private double sumDurations(List<Double> durations) {
        if (CollectionUtil.isEmpty(durations)) {
            return 0.0;
        }
        double sum = 0.0;
        for (Double d : durations) {
            if (Objects.nonNull(d)) {
                sum += d;
            }
        }
        return sum;
    }

    private Double durationAt(List<Double> durations, int index) {
        if (CollectionUtil.isEmpty(durations) || index < 0 || index >= durations.size()) {
            return null;
        }
        return durations.get(index);
    }

    private ComposeTrackItem emptyItem(double duration) {
        ComposeTrackItem item = new ComposeTrackItem();
        item.setType(ComposeTrackItemType.EMPTY);
        item.setDuration(duration);
        return item;
    }

    private String secToStr(Double seconds) {
        if (Objects.isNull(seconds)) {
            return null;
        }
        if (seconds == Math.floor(seconds) && !Double.isInfinite(seconds)) {
            return (long) (double) seconds + "s";
        }
        BigDecimal bd =
                BigDecimal.valueOf(seconds).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros();
        return bd.toPlainString() + "s";
    }

    private String registerFile(List<ComposeFileInfo> fileInfos, Map<String, String> fileIdByUrl, String url) {
        String existed = fileIdByUrl.get(url);
        if (StrUtil.isNotBlank(existed)) {
            return existed;
        }
        String fileId = "f" + (fileInfos.size() + 1);
        ComposeFileInfo info = new ComposeFileInfo();
        info.setFileId(fileId);
        info.setUrl(url);
        fileInfos.add(info);
        fileIdByUrl.put(url, fileId);
        return fileId;
    }

    private RightHandMediaTask buildTask(
            ComposeCommand command,
            String resolution,
            long estimatedSeconds,
            String traceId,
            ComposeBillingSnapshot snapshot,
            String processMode) {
        RightHandMediaTask task = new RightHandMediaTask();
        task.setUserId(command.getUserId());
        task.setProjectId(command.getProjectId());
        task.setEpisodeId(command.getEpisodeId());
        task.setMediaType(MEDIA_TYPE_COMPOSE);
        task.setProtocol(processMode);
        task.setModelName(processMode);
        task.setStatus(MediaTaskStatus.QUEUED.name());
        task.setDispatchMode(
                MpsConfigManager.MODE_LOCAL_FFMPEG.equals(processMode)
                        ? DispatchMode.POLL_ONLY.name()
                        : DispatchMode.CALLBACK_FIRST.name());
        task.setBillingTraceId(traceId);
        BigDecimal frozen = Objects.isNull(snapshot) ? null : snapshot.getFrozenCredits();
        task.setFrozenAmount(frozen);
        task.setBillingStatus(
                Objects.nonNull(frozen) && frozen.signum() > 0
                        ? MediaBillingStatus.FROZEN.name()
                        : MediaBillingStatus.INIT.name());
        task.setBillingSnapshotJson(JSON.toJSONString(snapshot));
        task.setComposeBatchId(command.getComposeBatchId());
        task.setParentTaskId(command.getParentTaskId());
        task.setCallbackCategory(command.getCallbackCategory());
        task.setCallbackRecordId(command.getCallbackRecordId());
        task.setRetryCount(0);
        Date now = new Date();
        task.setCreateTime(now);
        task.setUpdateTime(now);
        return task;
    }

    private Map<String, Object> assembleEditMediaRequest(
            ComposeCommand command,
            ComposeTracks tracks,
            String resolution,
            Long taskId,
            MpsProperties props,
            OssProperties storage,
            ComposeFrameSize frame) {
        Map<String, Object> request = new LinkedHashMap<>();

        List<Map<String, Object>> fileInfos = new ArrayList<>();
        for (ComposeFileInfo file : tracks.getFileInfos()) {
            Map<String, Object> fi = new LinkedHashMap<>();
            fi.put("Id", file.getFileId());
            Map<String, Object> inputInfo = new LinkedHashMap<>();
            String objectPath = resolveOwnedObjectPath(file.getUrl(), storage);
            if (StrUtil.isNotBlank(objectPath) && "cos".equalsIgnoreCase(storage.getUploadMode())) {
                inputInfo.put("Type", "COS");
                Map<String, Object> cosInput = new LinkedHashMap<>();
                cosInput.put("Bucket", storage.getCosBucketName());
                cosInput.put("Region", storage.getCosRegion());
                cosInput.put("Object", objectPath);
                inputInfo.put("CosInputInfo", cosInput);
            } else {
                inputInfo.put("Type", "URL");
                Map<String, Object> urlInput = new LinkedHashMap<>();
                urlInput.put("Url", file.getUrl());
                inputInfo.put("UrlInputInfo", urlInput);
            }
            fi.put("InputInfo", inputInfo);
            fileInfos.add(fi);
        }
        request.put("FileInfos", fileInfos);

        List<Map<String, Object>> mpsTracks = new ArrayList<>();
        addTrackIfPresent(mpsTracks, "Title", buildSubtitleTrackItems(tracks.getSubtitleItems()));
        addTrackIfPresent(mpsTracks, "Video", buildVideoTrackItems(tracks.getVideoItems()));
        if (hasPlayableItem(tracks.getAudioItems())) {
            addTrackIfPresent(mpsTracks, "Audio", buildAudioTrackItems(tracks.getAudioItems()));
        }
        if (hasPlayableItem(tracks.getBgmItems())) {
            addTrackIfPresent(mpsTracks, "Audio", buildAudioTrackItems(tracks.getBgmItems()));
        }

        Map<String, Object> composeConfig = new LinkedHashMap<>();
        composeConfig.put("Tracks", mpsTracks);
        composeConfig.put("Styles", buildSubtitleStyles(tracks.getSubtitleItems(), props));
        composeConfig.put("TargetInfo", buildTargetInfo());
        if (frame != null) {
            composeConfig.put("Canvas", Map.of("Width", frame.width(), "Height", frame.height()));
        }
        request.put("ComposeConfig", composeConfig);

        Map<String, Object> outputStorage = new LinkedHashMap<>();
        outputStorage.put("Type", "COS");
        Map<String, Object> cos = new LinkedHashMap<>();
        var processingCos = mediaCosConfigManager.forMps();
        cos.put("Bucket", processingCos.bucketName());
        cos.put("Region", processingCos.region());
        outputStorage.put("CosOutputStorage", cos);
        request.put("OutputStorage", outputStorage);

        String dir = StrUtil.isBlank(props.getOutputDir()) ? "/compose_result/" : props.getOutputDir();
        if (!dir.endsWith("/")) {
            dir = dir + "/";
        }
        request.put("OutputObjectPath", dir + "compose_" + taskId + ".{format}");

        if (StrUtil.isNotBlank(props.getTencentCallbackUrl())) {
            Map<String, Object> notify = new LinkedHashMap<>();
            notify.put("NotifyType", "URL");
            notify.put("NotifyUrl", props.getTencentCallbackUrl());
            request.put("TaskNotifyConfig", notify);
        }

        request.put("SessionContext", String.valueOf(taskId));
        request.put("SessionId", "compose_" + taskId);
        return request;
    }

    private Map<String, Object> assembleComposeRequest(
            ComposeCommand command,
            ComposeTracks tracks,
            String resolution,
            Long taskId,
            MpsProperties media,
            OssProperties storage) {
        String dir = normalizeOutputDir(media.getOutputDir());

        ComposeStorageSnapshot snapshot = new ComposeStorageSnapshot();
        snapshot.setMode(storage.getUploadMode());
        snapshot.setResourceAccessDomain(storage.getEffectiveResourceAccessDomain());
        if ("cos".equalsIgnoreCase(storage.getUploadMode())) {
            snapshot.setBucket(storage.getCosBucketName());
            snapshot.setRegion(storage.getCosRegion());
            snapshot.setPrefix(storage.getCosPrefix());
        } else if ("oss".equalsIgnoreCase(storage.getUploadMode())) {
            snapshot.setBucket(storage.getBucketName());
            snapshot.setRegion(resolveOssRegion(storage.getEndpoint()));
            snapshot.setEndpoint(storage.getEndpoint());
            snapshot.setPrefix(storage.getPrefix());
        } else if ("qiniu".equalsIgnoreCase(storage.getUploadMode())) {
            snapshot.setBucket(storage.getQiniuBucketName());
            snapshot.setPrefix(storage.getQiniuPrefix());
        }

        ComposeJobPlan plan = new ComposeJobPlan();
        plan.setTaskId(taskId);
        plan.setResolution(resolution);
        ComposeFrameSize frame = ComposeFrameSize.resolve(resolution, command.getAspectRatio());
        if (frame != null) {
            plan.setOutputWidth(frame.width());
            plan.setOutputHeight(frame.height());
        }
        plan.setCodec(media.getCodec());
        plan.setOutputObjectPath(dir + "compose_" + taskId + ".mp4");
        plan.setTracks(tracks);
        plan.setStorage(snapshot);

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("version", 2);
        request.put("composePlan", plan);
        request.put("storageSnapshot", snapshot);
        if (StrUtil.isNotBlank(command.getParentExecutionTraceId())) {
            request.put("parentExecutionTraceId", command.getParentExecutionTraceId());
        }
        if (MpsConfigManager.MODE_TENCENT_MPS.equals(media.getProcessMode())) {
            request.put(
                    "editMediaRequest",
                    assembleEditMediaRequest(command, tracks, resolution, taskId, media, storage, frame));
        }
        return request;
    }

    private String normalizeOutputDir(String configured) {
        String dir =
                StrUtil.blankToDefault(configured, "/compose_result/").trim().replace('\\', '/');
        if (!dir.startsWith("/")) {
            dir = "/" + dir;
        }
        return dir.endsWith("/") ? dir : dir + "/";
    }

    private String resolveOwnedObjectPath(String url, OssProperties storage) {
        if (StrUtil.isBlank(url) || storage == null) {
            return null;
        }
        try {
            if (url.startsWith("/")) {
                return isSafeObjectPath(url) ? url : null;
            }
            String resourceDomain = StrUtil.removeSuffix(storage.getEffectiveResourceAccessDomain(), "/");
            String cosOrigin =
                    "https://" + storage.getCosBucketName() + ".cos." + storage.getCosRegion() + ".myqcloud.com";
            if ((StrUtil.isNotBlank(resourceDomain) && url.startsWith(resourceDomain + "/"))
                    || url.startsWith(cosOrigin + "/")) {
                return java.net.URI.create(url).getPath();
            }
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.compose.service.impl.core_compose_service_impl.21", url));
        }
        return null;
    }

    private String resolveOssRegion(String endpoint) {
        String value = StrUtil.blankToDefault(endpoint, "").toLowerCase().replaceFirst("^https?://", "");
        int dot = value.indexOf('.');
        String host = dot >= 0 ? value.substring(0, dot) : value;
        host = host.replace("-internal", "").replace("-intranet", "");
        return host.startsWith("oss-") ? host.substring(4) : "";
    }

    private List<Map<String, Object>> buildVideoTrackItems(List<ComposeTrackItem> items) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (ComposeTrackItem item : items) {
            Map<String, Object> mpsItem = new LinkedHashMap<>();
            mpsItem.put("Type", "Video");
            Map<String, Object> video = new LinkedHashMap<>();
            Map<String, Object> sourceMedia = new LinkedHashMap<>();
            sourceMedia.put("FileId", item.getFileId());
            boolean trimmed =
                    Objects.nonNull(item.getSourceStartSeconds()) && Objects.nonNull(item.getSourceEndSeconds());
            if (trimmed) {
                sourceMedia.put("StartTime", secToStr(item.getSourceStartSeconds()));
                sourceMedia.put("EndTime", secToStr(item.getSourceEndSeconds()));
            }
            video.put("SourceMedia", sourceMedia);
            if (trimmed && Objects.nonNull(item.getTrackDurationSeconds())) {
                Map<String, Object> trackTime = new LinkedHashMap<>();
                trackTime.put("Duration", secToStr(item.getTrackDurationSeconds()));
                video.put("TrackTime", trackTime);
            }
            if (item.getVolume() != null) {
                video.put("AudioOperations", List.of(Map.of("Type", "Volume", "Volume", item.getVolume())));
            }
            mpsItem.put("Video", video);
            result.add(mpsItem);
        }
        return result;
    }

    private List<Map<String, Object>> buildAudioTrackItems(List<ComposeTrackItem> items) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (ComposeTrackItem item : items) {
            Map<String, Object> mpsItem = new LinkedHashMap<>();
            if (ComposeTrackItemType.EMPTY.equals(item.getType())) {
                mpsItem.put("Type", "Empty");
                Map<String, Object> empty = new LinkedHashMap<>();
                empty.put("Duration", secToStr(item.getDuration()));
                mpsItem.put("Empty", empty);
            } else {
                mpsItem.put("Type", "Audio");
                Map<String, Object> audio = new LinkedHashMap<>();
                Map<String, Object> sourceMedia = new LinkedHashMap<>();
                sourceMedia.put("FileId", item.getFileId());
                audio.put("SourceMedia", sourceMedia);
                if (Objects.nonNull(item.getStart()) || Objects.nonNull(item.getDuration())) {
                    Map<String, Object> trackTime = new LinkedHashMap<>();
                    if (Objects.nonNull(item.getStart())) {
                        trackTime.put("Start", secToStr(item.getStart()));
                    }
                    if (Objects.nonNull(item.getDuration())) {
                        trackTime.put("Duration", secToStr(item.getDuration()));
                    }
                    audio.put("TrackTime", trackTime);
                }
                if (Objects.nonNull(item.getVolume())) {
                    List<Map<String, Object>> ops = new ArrayList<>();
                    Map<String, Object> volumeOp = new LinkedHashMap<>();
                    volumeOp.put("Type", "Volume");
                    volumeOp.put("Volume", item.getVolume());
                    ops.add(volumeOp);
                    audio.put("AudioOperations", ops);
                }
                mpsItem.put("Audio", audio);
            }
            result.add(mpsItem);
        }
        return result;
    }

    private List<Map<String, Object>> buildSubtitleTrackItems(List<ComposeTrackItem> items) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (ComposeTrackItem item : items) {
            Map<String, Object> mpsItem = new LinkedHashMap<>();
            mpsItem.put("Type", "Subtitle");
            Map<String, Object> subtitle = new LinkedHashMap<>();
            subtitle.put("StyleId", "default_subtitle");
            subtitle.put("Text", item.getSubtitleText());
            Map<String, Object> trackTime = new LinkedHashMap<>();
            trackTime.put("Start", secToStr(item.getStart()));
            trackTime.put("Duration", secToStr(item.getDuration()));
            subtitle.put("TrackTime", trackTime);
            mpsItem.put("Subtitle", subtitle);
            result.add(mpsItem);
        }
        return result;
    }

    private List<Map<String, Object>> buildSubtitleStyles(List<ComposeTrackItem> subtitleItems, MpsProperties props) {
        List<Map<String, Object>> styles = new ArrayList<>();
        if (CollectionUtil.isEmpty(subtitleItems)) {
            return styles;
        }
        Map<String, Object> style = new LinkedHashMap<>();
        style.put("Id", "default_subtitle");
        style.put("Type", "Subtitle");
        Map<String, Object> subtitle = new LinkedHashMap<>();
        subtitle.put("FontType", "SimHei");
        subtitle.put("FontSize", StrUtil.isBlank(props.getSubtitleFontSize()) ? "5%" : props.getSubtitleFontSize());
        subtitle.put("FontColor", "#FFFFFFFF");
        subtitle.put("FontAlign", "Center");
        subtitle.put("MarginBottom", "10%");
        style.put("Subtitle", subtitle);
        styles.add(style);
        return styles;
    }

    private Map<String, Object> buildTargetInfo() {
        Map<String, Object> target = new LinkedHashMap<>();
        target.put("Container", "mp4");
        target.put("VideoStream", Map.of("Codec", "H.264"));
        return target;
    }

    private void addTrackIfPresent(List<Map<String, Object>> tracks, String type, List<Map<String, Object>> items) {
        if (CollectionUtil.isEmpty(items)) {
            return;
        }
        Map<String, Object> track = new LinkedHashMap<>();
        track.put("Type", type);
        track.put("Items", items);
        tracks.add(track);
    }

    private boolean hasPlayableItem(List<ComposeTrackItem> items) {
        if (CollectionUtil.isEmpty(items)) {
            return false;
        }
        for (ComposeTrackItem item : items) {
            if (!ComposeTrackItemType.EMPTY.equals(item.getType())) {
                return true;
            }
        }
        return false;
    }
}
