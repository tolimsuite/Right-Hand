package cn.tolim.righthand.application.core.compose.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.compose.ComposeConstants;
import cn.tolim.righthand.application.core.compose.dto.timeline.EpisodeTimelineGetRequest;
import cn.tolim.righthand.application.core.compose.dto.timeline.EpisodeTimelineResult;
import cn.tolim.righthand.application.core.compose.dto.timeline.EpisodeTimelineSaveRequest;
import cn.tolim.righthand.application.core.compose.dto.timeline.TimelineBgm;
import cn.tolim.righthand.application.core.compose.dto.timeline.TimelineData;
import cn.tolim.righthand.application.core.compose.dto.timeline.TimelineSegment;
import cn.tolim.righthand.application.core.compose.dto.timeline.TimelineSubtitleItem;
import cn.tolim.righthand.application.core.compose.dto.timeline.TimelineVideoItem;
import cn.tolim.righthand.application.core.compose.dto.timeline.TimelineVoiceItem;
import cn.tolim.righthand.application.core.compose.service.EpisodeTimelineService;
import cn.tolim.righthand.application.core.compose.service.StoryboardVideoSelectionResolver;
import cn.tolim.righthand.application.core.compose.util.MaterialUrlGuard;
import cn.tolim.righthand.application.core.compose.util.TimelineMediaFingerprint;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceLibrary;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandEpisodeEditor;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAudioRecordMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandEpisodeEditorMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandGenRecordMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiVoiceLibraryService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.project.service.IProjectContentGuardService;
import cn.tolim.righthand.application.core.voice.util.DialogueSubtitleFormatter;
import cn.tolim.righthand.application.core.voice.util.DialogueTextSanitizer;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class EpisodeTimelineServiceImpl implements EpisodeTimelineService {

    private static final String DEFAULT_RESOLUTION = "FHD";

    private static final String DEL_FLAG_NORMAL = "0";

    private static final int DEFAULT_VIDEO_VOLUME = 100;

    private static final int DEFAULT_VOICE_VOLUME = 100;

    private static final int DEFAULT_BGM_VOLUME = 30;

    private static final int DEFAULT_FONT_SIZE = 40;

    private static final String DEFAULT_FONT_COLOR = "#FFFFFF";

    private static final String DEFAULT_SUBTITLE_POSITION = "bottom";

    private static final int VOLUME_MIN = 0;
    private static final int VOLUME_MAX = 100;

    private static final int FONT_SIZE_MIN = 12;
    private static final int FONT_SIZE_MAX = 120;

    private static final BigDecimal SPEED_MIN = new BigDecimal("0.5");
    private static final BigDecimal SPEED_MAX = new BigDecimal("2.0");

    private static final BigDecimal PITCH_MIN = new BigDecimal("-12");
    private static final BigDecimal PITCH_MAX = new BigDecimal("12");

    private static final int MAX_SEGMENTS = 500;

    private static final int MAX_URL_LENGTH = 2048;

    private static final int MAX_SUBTITLE_LENGTH = 500;

    private static final int MAX_TTS_TEXT_LENGTH = 2000;

    private static final int MAX_JSON_LENGTH = 1_000_000;

    private final RightHandEpisodeEditorMapper rightHandEpisodeEditorMapper;

    private final RightHandGenRecordMapper rightHandGenRecordMapper;

    private final RightHandAudioRecordMapper rightHandAudioRecordMapper;

    private final IRightHandStoryboardService rightHandStoryboardService;

    private final IRightHandAiVoiceLibraryService rightHandAiVoiceLibraryService;

    private final IRightHandComicProjectService rightHandComicProjectService;

    private final MediaUrlResolver mediaUrlResolver;

    private final IProjectContentGuardService projectContentGuardService;

    private final StoryboardVideoSelectionResolver storyboardVideoSelectionResolver;

    @Override
    public EpisodeTimelineResult getTimeline(EpisodeTimelineGetRequest request) {
        validateLocateParams(
                Objects.isNull(request) ? null : request.getEpisodeEditorId(),
                Objects.isNull(request) ? null : request.getProjectId(),
                Objects.isNull(request) ? null : request.getEpisodeId());
        Long userId = SecurityUtils.getUserId();
        RightHandEpisodeEditor editor =
                resolveEditor(request.getEpisodeEditorId(), request.getProjectId(), request.getEpisodeId(), userId);

        TimelineData timeline = null;
        boolean rebuild = Boolean.TRUE.equals(request.getRebuild());
        String storedTimelineJson = editor.getTimelineJson();
        if (!rebuild && StrUtil.isNotBlank(editor.getTimelineJson())) {
            timeline = parseTimeline(editor.getTimelineJson());
        }
        if (Objects.isNull(timeline)) {
            timeline = buildInitialTimeline(editor, userId);
            persistTimeline(editor, timeline, userId, false);
        } else {
            canonicalize(timeline);
            if (!Objects.equals(editor.getExportStatus(), ComposeConstants.EXPORT_STATUS_COMPOSING)) {
                boolean backfilled = healAndBackfillTimeline(editor, userId, timeline);
                if (backfilled) {
                    canonicalize(timeline);
                    if (!persistBackfilledTimeline(editor, timeline, userId, storedTimelineJson)) {
                        TimelineData latest = reloadAndBackfillLatestTimeline(editor, userId);
                        if (Objects.nonNull(latest)) {
                            timeline = latest;
                        }
                    }
                }
            }
        }
        return toResult(editor, timeline);
    }

    @Override
    public EpisodeTimelineResult saveTimeline(EpisodeTimelineSaveRequest request) {
        if (Objects.isNull(request)
                || Objects.isNull(request.getTimeline())
                || Objects.isNull(request.getTimeline().getSegments())) {
            log.error(Messages.get("log.application_core.compose.service.impl.episode_timeline_service_impl.1"));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.2"));
        }
        validateLocateParams(request.getEpisodeEditorId(), request.getProjectId(), request.getEpisodeId());
        Long userId = SecurityUtils.getUserId();
        RightHandEpisodeEditor editor =
                resolveEditor(request.getEpisodeEditorId(), request.getProjectId(), request.getEpisodeId(), userId);

        if (Objects.equals(editor.getExportStatus(), ComposeConstants.EXPORT_STATUS_COMPOSING)) {
            log.info(Messages.get(
                    "log.application_core.compose.service.impl.episode_timeline_service_impl.2", editor.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.episode_timeline_service_impl.1"));
        }

        projectContentGuardService.assertProjectEditable(editor.getProjectId());

        TimelineData timeline = request.getTimeline();
        normalizeForSave(timeline);
        if (stripComposeSegmentVoices(editor.getId(), timeline, loadComposeVideoRecordIds(timeline, userId))) {
            canonicalize(timeline);
        }
        persistTimeline(editor, timeline, userId, true);
        log.info(Messages.get(
                "log.application_core.compose.service.impl.episode_timeline_service_impl.3",
                editor.getId(),
                timeline.getSegments().size()));
        return toResult(editor, timeline);
    }

    private void validateLocateParams(Long editorId, Long projectId, Long episodeId) {
        if (Objects.isNull(editorId) && (Objects.isNull(projectId) || Objects.isNull(episodeId))) {
            log.error(Messages.get("log.application_core.compose.service.impl.episode_timeline_service_impl.4"));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.2"));
        }
    }

    private RightHandEpisodeEditor resolveEditor(Long editorId, Long projectId, Long episodeId, Long userId) {
        if (Objects.nonNull(editorId)) {
            RightHandEpisodeEditor editor = rightHandEpisodeEditorMapper.selectById(editorId);
            if (Objects.isNull(editor) || !Objects.equals(DEL_FLAG_NORMAL, editor.getDelFlag())) {
                log.error(Messages.get(
                        "log.application_core.compose.service.impl.episode_timeline_service_impl.5", editorId));
                throw new ServiceException(Messages.get(
                        "error.application_core.compose.service.impl.episode_final_video_download_service_impl.3"));
            }
            if (!Objects.equals(editor.getUserId(), userId)) {
                log.error(Messages.get(
                        "log.application_core.compose.service.impl.episode_timeline_service_impl.6",
                        editorId,
                        editor.getUserId(),
                        userId));
                throw new ServiceException(Messages.get(
                        "error.application_core.compose.service.impl.episode_final_video_download_service_impl.4"));
            }
            return editor;
        }
        RightHandComicProject project = rightHandComicProjectService.getById(projectId);
        if (Objects.isNull(project) || !Objects.equals(project.getUserId(), userId)) {
            log.error(Messages.get(
                    "log.application_core.compose.service.impl.episode_timeline_service_impl.7", projectId, userId));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        RightHandEpisodeEditor existed = selectLatestEditor(projectId, episodeId, userId);
        if (Objects.nonNull(existed)) {
            return existed;
        }
        RightHandEpisodeEditor created = new RightHandEpisodeEditor();
        created.setUserId(userId);
        created.setProjectId(projectId);
        created.setEpisodeId(episodeId);
        created.setExportStatus(0);
        created.setExportProgress(0);
        created.setDelFlag(DEL_FLAG_NORMAL);
        Date now = new Date();
        created.setCreateTime(now);
        created.setUpdateTime(now);
        created.setCreateBy(String.valueOf(userId));
        try {
            rightHandEpisodeEditorMapper.insert(created);
        } catch (DuplicateKeyException e) {
            RightHandEpisodeEditor concurrent = selectLatestEditor(projectId, episodeId, userId);
            if (Objects.nonNull(concurrent)) {
                log.info(Messages.get(
                        "log.application_core.compose.service.impl.episode_timeline_service_impl.8",
                        concurrent.getId(),
                        projectId,
                        episodeId,
                        userId));
                return concurrent;
            }
            log.error(
                    Messages.get(
                            "log.application_core.compose.service.impl.episode_timeline_service_impl.9",
                            projectId,
                            episodeId,
                            userId),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.episode_timeline_service_impl.2"));
        }
        log.info(Messages.get(
                "log.application_core.compose.service.impl.episode_timeline_service_impl.10",
                created.getId(),
                projectId,
                episodeId,
                userId));
        return created;
    }

    private RightHandEpisodeEditor selectLatestEditor(Long projectId, Long episodeId, Long userId) {
        return rightHandEpisodeEditorMapper
                .selectList(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                        .select(
                                RightHandEpisodeEditor::getId, RightHandEpisodeEditor::getUserId,
                                RightHandEpisodeEditor::getProjectId, RightHandEpisodeEditor::getEpisodeId,
                                RightHandEpisodeEditor::getTimelineJson, RightHandEpisodeEditor::getExportStatus,
                                RightHandEpisodeEditor::getExportProgress, RightHandEpisodeEditor::getFinalVideoUrl,
                                RightHandEpisodeEditor::getErrorMsg, RightHandEpisodeEditor::getDelFlag)
                        .eq(RightHandEpisodeEditor::getUserId, userId)
                        .eq(RightHandEpisodeEditor::getProjectId, projectId)
                        .eq(RightHandEpisodeEditor::getEpisodeId, episodeId)
                        .eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByDesc(RightHandEpisodeEditor::getId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private TimelineData buildInitialTimeline(RightHandEpisodeEditor editor, Long userId) {
        List<RightHandStoryboard> storyboards =
                rightHandStoryboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(
                                RightHandStoryboard::getId,
                                RightHandStoryboard::getSortOrder,
                                RightHandStoryboard::getDialogueText,
                                RightHandStoryboard::getFinalVideoId,
                                RightHandStoryboard::getFinalAudioId)
                        .eq(RightHandStoryboard::getProjectId, editor.getProjectId())
                        .eq(RightHandStoryboard::getEpisodeId, editor.getEpisodeId())
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByAsc(RightHandStoryboard::getSortOrder)
                        .orderByAsc(RightHandStoryboard::getId));

        TimelineData timeline = new TimelineData();
        timeline.setVersion(ComposeConstants.TIMELINE_VERSION);
        timeline.setResolution(DEFAULT_RESOLUTION);
        timeline.setSegments(new ArrayList<>());
        timeline.setBgm(defaultBgm());
        if (CollectionUtil.isEmpty(storyboards)) {
            canonicalize(timeline);
            return timeline;
        }

        Set<Long> storyboardIds = new LinkedHashSet<>();
        for (RightHandStoryboard sb : storyboards) {
            storyboardIds.add(sb.getId());
        }
        Map<Long, RightHandGenRecord> videoBySb = storyboardVideoSelectionResolver.resolve(
                editor.getProjectId(), editor.getEpisodeId(), userId, storyboardIds);
        Map<Long, RightHandAudioRecord> audioBySb = loadAudioRecords(storyboards, storyboardIds, userId);
        Map<Long, RightHandAiVoiceLibrary> voiceLibById = loadVoiceLibraries(audioBySb);

        double total = 0.0;
        int order = 1;
        for (RightHandStoryboard sb : storyboards) {
            TimelineSegment segment = new TimelineSegment();
            segment.setStoryboardId(sb.getId());
            segment.setSortOrder(order++);
            RightHandGenRecord videoRecord = videoBySb.get(sb.getId());
            TimelineVideoItem video = buildVideoItem(videoRecord);
            segment.setVideo(video);
            segment.setVoice(
                    isComposeVideo(videoRecord) ? null : buildVoiceItem(audioBySb.get(sb.getId()), voiceLibById));
            segment.setSubtitle(buildSubtitleItem(sb.getDialogueText()));
            timeline.getSegments().add(segment);
            total += Objects.isNull(video.getDurationSeconds()) ? 0.0 : video.getDurationSeconds();
        }
        timeline.setTotalDurationSeconds(total);
        canonicalize(timeline);
        return timeline;
    }

    private boolean healAndBackfillTimeline(RightHandEpisodeEditor editor, Long userId, TimelineData timeline) {
        boolean changed = synchronizeManagedVideos(editor, userId, timeline);
        Set<Long> composeVideoRecordIds = loadComposeVideoRecordIds(timeline, userId);
        changed = stripComposeSegmentVoices(editor.getId(), timeline, composeVideoRecordIds) | changed;
        changed = backfillMissingVoices(editor, userId, timeline, composeVideoRecordIds) | changed;
        return changed;
    }

    private boolean stripComposeSegmentVoices(
            Long episodeEditorId, TimelineData timeline, Set<Long> composeVideoRecordIds) {
        if (Objects.isNull(timeline)
                || CollectionUtil.isEmpty(timeline.getSegments())
                || CollectionUtil.isEmpty(composeVideoRecordIds)) {
            return false;
        }
        int stripped = 0;
        for (TimelineSegment segment : timeline.getSegments()) {
            if (isComposeVideoSegment(segment, composeVideoRecordIds)
                    && Objects.nonNull(segment.getVoice())
                    && StrUtil.isNotBlank(segment.getVoice().getUrl())) {
                segment.setVoice(null);
                invalidateStaleTimedSubtitles(segment, null);
                stripped++;
            }
        }
        if (stripped > 0) {
            log.info(Messages.get(
                    "log.application_core.compose.service.impl.episode_timeline_service_impl.11",
                    episodeEditorId,
                    stripped));
        }
        return stripped > 0;
    }

    private boolean synchronizeManagedVideos(RightHandEpisodeEditor editor, Long userId, TimelineData timeline) {
        if (Objects.isNull(timeline) || CollectionUtil.isEmpty(timeline.getSegments())) {
            return false;
        }
        Set<Long> managedStoryboardIds = new LinkedHashSet<>();
        for (TimelineSegment segment : timeline.getSegments()) {
            if (Objects.isNull(segment) || Objects.isNull(segment.getStoryboardId())) {
                continue;
            }
            TimelineVideoItem video = segment.getVideo();
            if (Objects.isNull(video) || StrUtil.isBlank(video.getUrl()) || Objects.nonNull(video.getGenRecordId())) {
                managedStoryboardIds.add(segment.getStoryboardId());
            }
        }
        if (managedStoryboardIds.isEmpty()) {
            return false;
        }
        Map<Long, RightHandGenRecord> preferredVideos = storyboardVideoSelectionResolver.resolve(
                editor.getProjectId(), editor.getEpisodeId(), userId, managedStoryboardIds);
        int synchronizedCount = 0;
        for (TimelineSegment segment : timeline.getSegments()) {
            if (Objects.isNull(segment) || !managedStoryboardIds.contains(segment.getStoryboardId())) {
                continue;
            }
            RightHandGenRecord preferred = preferredVideos.get(segment.getStoryboardId());
            if (Objects.isNull(preferred)) {
                continue;
            }
            TimelineVideoItem current = segment.getVideo();
            if (Objects.nonNull(current) && Objects.equals(current.getGenRecordId(), preferred.getId())) {
                continue;
            }
            TimelineVideoItem replacement = buildVideoItem(preferred);
            if (Objects.nonNull(current)) {
                replacement.setVolume(current.getVolume());
                replacement.setMuted(current.getMuted());
            }
            segment.setVideo(replacement);
            if (isComposeVideo(preferred)) {
                segment.setVoice(null);
            }
            invalidateStaleTimedSubtitles(segment, preferred);
            synchronizedCount++;
        }
        if (synchronizedCount > 0) {
            log.info(Messages.get(
                    "log.application_core.compose.service.impl.episode_timeline_service_impl.12",
                    editor.getId(),
                    synchronizedCount));
        }
        return synchronizedCount > 0;
    }

    private void invalidateStaleTimedSubtitles(TimelineSegment segment, RightHandGenRecord preferred) {
        TimelineSubtitleItem subtitle = segment.getSubtitle();
        if (Objects.isNull(subtitle)) {
            return;
        }
        String currentFingerprint = currentRecognitionFingerprint(segment, preferred);
        boolean hasAlignment = CollectionUtil.isNotEmpty(subtitle.getCues())
                || StrUtil.isNotBlank(subtitle.getSourceMediaFingerprint());
        if (hasAlignment && !Objects.equals(currentFingerprint, subtitle.getSourceMediaFingerprint())) {
            clearSubtitleAlignment(subtitle);
        }
    }

    private String currentRecognitionFingerprint(TimelineSegment segment, RightHandGenRecord preferred) {
        TimelineVoiceItem voice = segment.getVoice();
        if (Objects.nonNull(voice) && StrUtil.isNotBlank(voice.getUrl())) {
            return TimelineMediaFingerprint.of(null, voice.getUrl());
        }
        if (Objects.nonNull(preferred)) {
            return TimelineMediaFingerprint.of(preferred.getId(), preferred.getFileUrl());
        }
        TimelineVideoItem video = segment.getVideo();
        return Objects.isNull(video) ? null : TimelineMediaFingerprint.of(video.getGenRecordId(), video.getUrl());
    }

    private void clearSubtitleAlignment(TimelineSubtitleItem subtitle) {
        subtitle.setCues(null);
        subtitle.setSourceMediaFingerprint(null);
        subtitle.setSourceDialogueFingerprint(null);
        subtitle.setRecognitionStatus(null);
        subtitle.setRecognitionProvider(null);
        subtitle.setRecognitionUpdatedAt(null);
        subtitle.setRecognitionError(null);
    }

    private boolean backfillMissingVoices(
            RightHandEpisodeEditor editor, Long userId, TimelineData timeline, Set<Long> composeVideoRecordIds) {
        if (Objects.isNull(timeline) || CollectionUtil.isEmpty(timeline.getSegments())) {
            return false;
        }
        Set<Long> missingStoryboardIds = new LinkedHashSet<>();
        for (TimelineSegment segment : timeline.getSegments()) {
            if (Objects.nonNull(segment)
                    && Objects.nonNull(segment.getStoryboardId())
                    && !isComposeVideoSegment(segment, composeVideoRecordIds)
                    && (Objects.isNull(segment.getVoice())
                            || StrUtil.isBlank(segment.getVoice().getUrl()))) {
                missingStoryboardIds.add(segment.getStoryboardId());
            }
        }
        if (missingStoryboardIds.isEmpty()) {
            return false;
        }

        List<RightHandStoryboard> storyboards =
                rightHandStoryboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(RightHandStoryboard::getId, RightHandStoryboard::getFinalAudioId)
                        .eq(RightHandStoryboard::getProjectId, editor.getProjectId())
                        .eq(RightHandStoryboard::getEpisodeId, editor.getEpisodeId())
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                        .in(RightHandStoryboard::getId, missingStoryboardIds));
        if (CollectionUtil.isEmpty(storyboards)) {
            return false;
        }
        Set<Long> validStoryboardIds = new LinkedHashSet<>();
        for (RightHandStoryboard storyboard : storyboards) {
            validStoryboardIds.add(storyboard.getId());
        }
        Map<Long, RightHandAudioRecord> audioBySb = loadAudioRecords(storyboards, validStoryboardIds, userId);
        if (audioBySb.isEmpty()) {
            return false;
        }
        Map<Long, RightHandAiVoiceLibrary> voiceLibById = loadVoiceLibraries(audioBySb);

        int filled = 0;
        for (TimelineSegment segment : timeline.getSegments()) {
            if (Objects.isNull(segment)
                    || Objects.isNull(segment.getStoryboardId())
                    || isComposeVideoSegment(segment, composeVideoRecordIds)
                    || (Objects.nonNull(segment.getVoice())
                            && StrUtil.isNotBlank(segment.getVoice().getUrl()))) {
                continue;
            }
            RightHandAudioRecord record = audioBySb.get(segment.getStoryboardId());
            if (Objects.nonNull(record)) {
                segment.setVoice(buildVoiceItem(record, voiceLibById));
                filled++;
            }
        }
        if (filled > 0) {
            log.info(Messages.get(
                    "log.application_core.compose.service.impl.episode_timeline_service_impl.13",
                    editor.getId(),
                    filled));
        }
        return filled > 0;
    }

    private boolean isComposeVideo(RightHandGenRecord record) {
        return Objects.nonNull(record) && Objects.equals(ComposeConstants.GEN_TYPE_COMPOSE, record.getGenType());
    }

    private boolean isComposeVideoSegment(TimelineSegment segment, Set<Long> composeVideoRecordIds) {
        return Objects.nonNull(segment)
                && Objects.nonNull(segment.getVideo())
                && Objects.nonNull(segment.getVideo().getGenRecordId())
                && composeVideoRecordIds.contains(segment.getVideo().getGenRecordId());
    }

    private Set<Long> loadComposeVideoRecordIds(TimelineData timeline, Long userId) {
        Set<Long> genRecordIds = new LinkedHashSet<>();
        for (TimelineSegment segment : timeline.getSegments()) {
            if (Objects.nonNull(segment)
                    && Objects.nonNull(segment.getVideo())
                    && Objects.nonNull(segment.getVideo().getGenRecordId())) {
                genRecordIds.add(segment.getVideo().getGenRecordId());
            }
        }
        if (genRecordIds.isEmpty()) {
            return Set.of();
        }
        List<RightHandGenRecord> records =
                rightHandGenRecordMapper.selectList(new LambdaQueryWrapper<RightHandGenRecord>()
                        .select(RightHandGenRecord::getId)
                        .in(RightHandGenRecord::getId, genRecordIds)
                        .eq(RightHandGenRecord::getUserId, userId)
                        .eq(RightHandGenRecord::getGenType, ComposeConstants.GEN_TYPE_COMPOSE));
        Set<Long> result = new LinkedHashSet<>();
        for (RightHandGenRecord record : records) {
            result.add(record.getId());
        }
        return result;
    }

    private Map<Long, RightHandAudioRecord> loadAudioRecords(
            List<RightHandStoryboard> storyboards, Set<Long> storyboardIds, Long userId) {
        List<RightHandAudioRecord> records =
                rightHandAudioRecordMapper.selectList(new LambdaQueryWrapper<RightHandAudioRecord>()
                        .select(
                                RightHandAudioRecord::getId,
                                RightHandAudioRecord::getStoryboardId,
                                RightHandAudioRecord::getAudioUrl,
                                RightHandAudioRecord::getDurationMs,
                                RightHandAudioRecord::getTtsText,
                                RightHandAudioRecord::getVoiceLibraryId,
                                RightHandAudioRecord::getVoiceModelId,
                                RightHandAudioRecord::getTimbreCode)
                        .eq(RightHandAudioRecord::getUserId, userId)
                        .in(RightHandAudioRecord::getStoryboardId, storyboardIds)
                        .eq(RightHandAudioRecord::getStatus, MediaTaskStatus.SUCCEEDED.name())
                        .eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL)
                        .isNotNull(RightHandAudioRecord::getAudioUrl)
                        .orderByAsc(RightHandAudioRecord::getId));
        Map<Long, RightHandAudioRecord> byId = new HashMap<>();
        Map<Long, RightHandAudioRecord> latestBySb = new HashMap<>();
        for (RightHandAudioRecord record : records) {
            if (DialogueTextSanitizer.isNoDialoguePlaceholder(record.getTtsText())) {
                continue;
            }
            byId.put(record.getId(), record);
            latestBySb.put(record.getStoryboardId(), record);
        }
        Map<Long, RightHandAudioRecord> result = new HashMap<>();
        for (RightHandStoryboard sb : storyboards) {
            RightHandAudioRecord chosen = Objects.nonNull(sb.getFinalAudioId()) ? byId.get(sb.getFinalAudioId()) : null;
            if (Objects.isNull(chosen)) {
                chosen = latestBySb.get(sb.getId());
            }
            if (Objects.nonNull(chosen)) {
                result.put(sb.getId(), chosen);
            }
        }
        return result;
    }

    private Map<Long, RightHandAiVoiceLibrary> loadVoiceLibraries(Map<Long, RightHandAudioRecord> audioBySb) {
        Set<Long> voiceLibraryIds = new LinkedHashSet<>();
        for (RightHandAudioRecord record : audioBySb.values()) {
            if (Objects.nonNull(record.getVoiceLibraryId())) {
                voiceLibraryIds.add(record.getVoiceLibraryId());
            }
        }
        Map<Long, RightHandAiVoiceLibrary> result = new HashMap<>();
        if (voiceLibraryIds.isEmpty()) {
            return result;
        }
        List<RightHandAiVoiceLibrary> voices =
                rightHandAiVoiceLibraryService.list(Wrappers.<RightHandAiVoiceLibrary>lambdaQuery()
                        .select(
                                RightHandAiVoiceLibrary::getId, RightHandAiVoiceLibrary::getVoiceName,
                                RightHandAiVoiceLibrary::getDefaultSpeed, RightHandAiVoiceLibrary::getDefaultPitch)
                        .in(RightHandAiVoiceLibrary::getId, voiceLibraryIds));
        for (RightHandAiVoiceLibrary voice : voices) {
            result.put(voice.getId(), voice);
        }
        return result;
    }

    private TimelineVideoItem buildVideoItem(RightHandGenRecord record) {
        TimelineVideoItem item = new TimelineVideoItem();
        item.setVolume(DEFAULT_VIDEO_VOLUME);
        item.setMuted(false);
        if (Objects.isNull(record)) {
            item.setDurationSeconds(0.0);
            return item;
        }
        item.setGenRecordId(record.getId());
        item.setUrl(record.getFileUrl());
        item.setDurationSeconds(
                Objects.isNull(record.getVideoDuration())
                        ? 0.0
                        : record.getVideoDuration().doubleValue());
        return item;
    }

    private TimelineVoiceItem buildVoiceItem(
            RightHandAudioRecord record, Map<Long, RightHandAiVoiceLibrary> voiceLibById) {
        if (Objects.isNull(record)) {
            return null;
        }
        TimelineVoiceItem item = new TimelineVoiceItem();
        item.setAudioRecordId(record.getId());
        item.setUrl(record.getAudioUrl());
        item.setDurationSeconds(Objects.isNull(record.getDurationMs()) ? 0.0 : record.getDurationMs() / 1000.0);
        item.setVolume(DEFAULT_VOICE_VOLUME);
        item.setMuted(false);
        item.setTtsText(record.getTtsText());
        item.setVoiceLibraryId(record.getVoiceLibraryId());
        item.setVoiceModelId(record.getVoiceModelId());
        item.setTimbreCode(record.getTimbreCode());
        RightHandAiVoiceLibrary voice =
                Objects.isNull(record.getVoiceLibraryId()) ? null : voiceLibById.get(record.getVoiceLibraryId());
        if (Objects.nonNull(voice)) {
            item.setVoiceName(voice.getVoiceName());
            item.setSpeed(voice.getDefaultSpeed());
            item.setPitch(voice.getDefaultPitch());
        }
        return item;
    }

    private TimelineSubtitleItem buildSubtitleItem(String dialogueText) {
        String text = DialogueSubtitleFormatter.format(dialogueText);
        if (StrUtil.isBlank(text)) {
            return null;
        }
        TimelineSubtitleItem item = new TimelineSubtitleItem();
        item.setText(text);
        item.setFontSize(DEFAULT_FONT_SIZE);
        item.setFontColor(DEFAULT_FONT_COLOR);
        item.setPosition(DEFAULT_SUBTITLE_POSITION);
        item.setShow(true);
        return item;
    }

    private TimelineBgm defaultBgm() {
        TimelineBgm bgm = new TimelineBgm();
        bgm.setVolume(DEFAULT_BGM_VOLUME);
        bgm.setLoop(true);
        bgm.setFade(true);
        return bgm;
    }

    private void normalizeForSave(TimelineData timeline) {
        if (timeline.getSegments().size() > MAX_SEGMENTS) {
            log.error(Messages.get(
                    "log.application_core.compose.service.impl.episode_timeline_service_impl.14",
                    timeline.getSegments().size()));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.episode_timeline_service_impl.3"));
        }
        timeline.setVersion(ComposeConstants.TIMELINE_VERSION);
        String resolution = StrUtil.isBlank(timeline.getResolution())
                ? DEFAULT_RESOLUTION
                : timeline.getResolution().trim().toUpperCase();
        timeline.setResolution(
                ComposeConstants.VALID_RESOLUTIONS.contains(resolution) ? resolution : DEFAULT_RESOLUTION);

        double total = 0.0;
        Set<Long> storyboardIds = new LinkedHashSet<>();
        for (int i = 0; i < timeline.getSegments().size(); i++) {
            TimelineSegment segment = timeline.getSegments().get(i);
            if (Objects.isNull(segment)) {
                log.error(
                        Messages.get("log.application_core.compose.service.impl.episode_timeline_service_impl.15", i));
                throw new ServiceException(
                        Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.2"));
            }
            if (Objects.isNull(segment.getStoryboardId()) || segment.getStoryboardId() <= 0) {
                log.error(Messages.get(
                        "log.application_core.compose.service.impl.episode_timeline_service_impl.16",
                        i,
                        segment.getStoryboardId()));
                throw new ServiceException(
                        Messages.get("error.application_core.compose.service.impl.episode_timeline_service_impl.4"));
            }
            if (!storyboardIds.add(segment.getStoryboardId())) {
                log.error(Messages.get(
                        "log.application_core.compose.service.impl.episode_timeline_service_impl.17",
                        segment.getStoryboardId()));
                throw new ServiceException(
                        Messages.get("error.application_core.compose.service.impl.episode_timeline_service_impl.5"));
            }
            if (Objects.isNull(segment.getVideo())) {
                segment.setVideo(new TimelineVideoItem());
            }
            TimelineVideoItem video = segment.getVideo();
            video.setUrl(normalizeUrl(video.getUrl(), "视频", i));
            video.setDurationSeconds(nonNegative(video.getDurationSeconds()));
            video.setVolume(clampVolume(video.getVolume(), DEFAULT_VIDEO_VOLUME));
            video.setMuted(Boolean.TRUE.equals(video.getMuted()));
            total += video.getDurationSeconds();

            TimelineVoiceItem voice = segment.getVoice();
            if (Objects.nonNull(voice)) {
                voice.setUrl(normalizeUrl(voice.getUrl(), "配音", i));
                voice.setDurationSeconds(nonNegative(voice.getDurationSeconds()));
                voice.setVolume(clampVolume(voice.getVolume(), DEFAULT_VOICE_VOLUME));
                voice.setMuted(Boolean.TRUE.equals(voice.getMuted()));
                voice.setSpeed(clampDecimal(voice.getSpeed(), SPEED_MIN, SPEED_MAX));
                voice.setPitch(clampDecimal(voice.getPitch(), PITCH_MIN, PITCH_MAX));
                if (StrUtil.isNotBlank(voice.getTtsText()) && voice.getTtsText().length() > MAX_TTS_TEXT_LENGTH) {
                    log.error(Messages.get(
                            "log.application_core.compose.service.impl.episode_timeline_service_impl.18",
                            i,
                            voice.getTtsText().length()));
                    throw new ServiceException(Messages.get(
                            "error.application_core.compose.service.impl.episode_timeline_service_impl.6"));
                }
            }

            TimelineSubtitleItem subtitle = segment.getSubtitle();
            if (Objects.nonNull(subtitle)) {
                if (StrUtil.isNotBlank(subtitle.getText()) && subtitle.getText().length() > MAX_SUBTITLE_LENGTH) {
                    log.error(Messages.get(
                            "log.application_core.compose.service.impl.episode_timeline_service_impl.19",
                            i,
                            subtitle.getText().length()));
                    throw new ServiceException(Messages.get(
                            "error.application_core.compose.service.impl.episode_timeline_service_impl.7"));
                }
                subtitle.setFontSize(clampInt(subtitle.getFontSize(), FONT_SIZE_MIN, FONT_SIZE_MAX, DEFAULT_FONT_SIZE));
                if (StrUtil.isBlank(subtitle.getFontColor())) {
                    subtitle.setFontColor(DEFAULT_FONT_COLOR);
                }
                if (StrUtil.isBlank(subtitle.getPosition())) {
                    subtitle.setPosition(DEFAULT_SUBTITLE_POSITION);
                }
                if (Objects.isNull(subtitle.getShow())) {
                    subtitle.setShow(true);
                }
                if (StrUtil.isBlank(subtitle.getText())) {
                    clearSubtitleAlignment(subtitle);
                } else {
                    invalidateStaleTimedSubtitles(segment, null);
                }
            }
        }
        timeline.setTotalDurationSeconds(total);

        if (Objects.isNull(timeline.getBgm())) {
            timeline.setBgm(defaultBgm());
        }
        TimelineBgm bgm = timeline.getBgm();
        bgm.setUrl(normalizeUrl(bgm.getUrl(), "背景音乐", -1));
        bgm.setVolume(clampVolume(bgm.getVolume(), DEFAULT_BGM_VOLUME));
        if (Objects.isNull(bgm.getLoop())) {
            bgm.setLoop(true);
        }
        if (Objects.isNull(bgm.getFade())) {
            bgm.setFade(true);
        }
        canonicalize(timeline);
    }

    private void canonicalize(TimelineData timeline) {
        if (Objects.isNull(timeline.getVersion())) {
            timeline.setVersion(ComposeConstants.TIMELINE_VERSION);
        }
        if (StrUtil.isBlank(timeline.getResolution())) {
            timeline.setResolution(DEFAULT_RESOLUTION);
        }
        if (Objects.isNull(timeline.getSegments())) {
            timeline.setSegments(new ArrayList<>());
        }
        double total = 0.0;
        int order = 1;
        for (TimelineSegment segment : timeline.getSegments()) {
            segment.setSortOrder(order++);
            if (Objects.isNull(segment.getVideo())) {
                segment.setVideo(new TimelineVideoItem());
            }
            TimelineVideoItem video = segment.getVideo();
            video.setDurationSeconds(nonNegative(video.getDurationSeconds()));
            video.setVolume(clampVolume(video.getVolume(), DEFAULT_VIDEO_VOLUME));
            video.setMuted(Boolean.TRUE.equals(video.getMuted()));
            total += video.getDurationSeconds();
            if (Objects.isNull(segment.getVoice())) {
                segment.setVoice(new TimelineVoiceItem());
            }
            TimelineVoiceItem voice = segment.getVoice();
            voice.setDurationSeconds(nonNegative(voice.getDurationSeconds()));
            voice.setVolume(clampVolume(voice.getVolume(), DEFAULT_VOICE_VOLUME));
            voice.setMuted(Boolean.TRUE.equals(voice.getMuted()));
            if (Objects.isNull(segment.getSubtitle())) {
                segment.setSubtitle(new TimelineSubtitleItem());
            }
            TimelineSubtitleItem subtitle = segment.getSubtitle();
            subtitle.setFontSize(clampInt(subtitle.getFontSize(), FONT_SIZE_MIN, FONT_SIZE_MAX, DEFAULT_FONT_SIZE));
            if (StrUtil.isBlank(subtitle.getFontColor())) {
                subtitle.setFontColor(DEFAULT_FONT_COLOR);
            }
            if (StrUtil.isBlank(subtitle.getPosition())) {
                subtitle.setPosition(DEFAULT_SUBTITLE_POSITION);
            }
            if (Objects.isNull(subtitle.getShow())) {
                subtitle.setShow(true);
            }
        }
        timeline.setTotalDurationSeconds(total);
        if (Objects.isNull(timeline.getBgm())) {
            timeline.setBgm(defaultBgm());
        }
        TimelineBgm bgm = timeline.getBgm();
        bgm.setVolume(clampVolume(bgm.getVolume(), DEFAULT_BGM_VOLUME));
        if (Objects.isNull(bgm.getLoop())) {
            bgm.setLoop(true);
        }
        if (Objects.isNull(bgm.getFade())) {
            bgm.setFade(true);
        }
    }

    private String normalizeUrl(String url, String label, int index) {
        if (StrUtil.isBlank(url)) {
            return null;
        }
        String trimmed = url.trim();
        String lower = trimmed.toLowerCase();
        if (lower.startsWith("data:") || lower.contains(";base64,") || trimmed.length() > MAX_URL_LENGTH) {
            log.error(Messages.get(
                    "log.application_core.compose.service.impl.episode_timeline_service_impl.20",
                    label,
                    index,
                    trimmed.length()));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.episode_timeline_service_impl.8"));
        }
        if (MaterialUrlGuard.isForbidden(trimmed)) {
            log.error(Messages.get(
                    "log.application_core.compose.service.impl.episode_timeline_service_impl.21",
                    label,
                    index,
                    trimmed));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.episode_timeline_service_impl.9"));
        }
        return mediaUrlResolver.toRelativePath(trimmed);
    }

    private boolean persistBackfilledTimeline(
            RightHandEpisodeEditor editor, TimelineData timeline, Long userId, String expectedTimelineJson) {
        String json = serializeTimeline(editor.getId(), timeline);
        LambdaUpdateWrapper<RightHandEpisodeEditor> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandEpisodeEditor::getId, editor.getId());
        update.eq(RightHandEpisodeEditor::getTimelineJson, expectedTimelineJson);
        update.set(RightHandEpisodeEditor::getTimelineJson, json);
        update.set(RightHandEpisodeEditor::getUpdateTime, new Date());
        update.set(RightHandEpisodeEditor::getUpdateBy, String.valueOf(userId));
        int affected = rightHandEpisodeEditorMapper.update(null, update);
        if (affected <= 0) {
            log.info(Messages.get(
                    "log.application_core.compose.service.impl.episode_timeline_service_impl.22", editor.getId()));
            return false;
        }
        editor.setTimelineJson(json);
        return true;
    }

    private TimelineData reloadAndBackfillLatestTimeline(RightHandEpisodeEditor editor, Long userId) {
        RightHandEpisodeEditor latest = rightHandEpisodeEditorMapper
                .selectList(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                        .select(RightHandEpisodeEditor::getId, RightHandEpisodeEditor::getTimelineJson)
                        .eq(RightHandEpisodeEditor::getId, editor.getId())
                        .eq(RightHandEpisodeEditor::getUserId, userId)
                        .eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(latest) || StrUtil.isBlank(latest.getTimelineJson())) {
            return null;
        }
        TimelineData timeline = parseTimeline(latest.getTimelineJson());
        if (Objects.isNull(timeline)) {
            return null;
        }
        canonicalize(timeline);
        if (healAndBackfillTimeline(editor, userId, timeline)) {
            canonicalize(timeline);
        }
        return timeline;
    }

    private void persistTimeline(
            RightHandEpisodeEditor editor, TimelineData timeline, Long userId, boolean resetExportStatus) {
        String json = serializeTimeline(editor.getId(), timeline);
        LambdaUpdateWrapper<RightHandEpisodeEditor> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandEpisodeEditor::getId, editor.getId());
        if (resetExportStatus) {
            update.and(wrapper -> wrapper.isNull(RightHandEpisodeEditor::getExportStatus)
                    .or()
                    .ne(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_COMPOSING));
        }
        update.set(RightHandEpisodeEditor::getTimelineJson, json);
        boolean resetStatus = resetExportStatus
                && (Objects.equals(editor.getExportStatus(), ComposeConstants.EXPORT_STATUS_SUCCESS)
                        || Objects.equals(editor.getExportStatus(), ComposeConstants.EXPORT_STATUS_FAILED));
        if (resetStatus) {
            update.set(RightHandEpisodeEditor::getExportStatus, 0);
            editor.setExportStatus(0);
        }
        update.set(RightHandEpisodeEditor::getUpdateTime, new Date());
        update.set(RightHandEpisodeEditor::getUpdateBy, String.valueOf(userId));
        int updated = rightHandEpisodeEditorMapper.update(null, update);
        if (resetExportStatus && updated != 1) {
            log.info(Messages.get(
                    "log.application_core.compose.service.impl.episode_timeline_service_impl.23", editor.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.episode_timeline_service_impl.1"));
        }
        editor.setTimelineJson(json);
    }

    private String serializeTimeline(Long editorId, TimelineData timeline) {
        String json = JSON.toJSONString(timeline);
        if (json.length() > MAX_JSON_LENGTH) {
            log.error(Messages.get(
                    "log.application_core.compose.service.impl.episode_timeline_service_impl.24",
                    editorId,
                    json.length()));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.episode_timeline_service_impl.10"));
        }
        return json;
    }

    private TimelineData parseTimeline(String json) {
        try {
            TimelineData timeline = JSON.parseObject(json, TimelineData.class);
            if (!isCurrentTimeline(timeline)) {
                log.warn(Messages.get(
                        "log.application_core.compose.service.impl.episode_timeline_service_impl.25",
                        Objects.isNull(timeline) ? null : timeline.getVersion()));
                return null;
            }
            return timeline;
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.compose.service.impl.episode_timeline_service_impl.26", ex.getMessage()));
            return null;
        }
    }

    private boolean isCurrentTimeline(TimelineData timeline) {
        if (Objects.isNull(timeline)
                || !Objects.equals(timeline.getVersion(), ComposeConstants.TIMELINE_VERSION)
                || StrUtil.isBlank(timeline.getResolution())
                || !ComposeConstants.isValidResolution(timeline.getResolution())
                || Objects.isNull(timeline.getTotalDurationSeconds())
                || !Double.isFinite(timeline.getTotalDurationSeconds())
                || timeline.getTotalDurationSeconds() < 0
                || Objects.isNull(timeline.getSegments())
                || Objects.isNull(timeline.getBgm())) {
            return false;
        }
        Set<Long> storyboardIds = new LinkedHashSet<>();
        for (TimelineSegment segment : timeline.getSegments()) {
            if (Objects.isNull(segment)
                    || Objects.isNull(segment.getStoryboardId())
                    || segment.getStoryboardId() <= 0
                    || Objects.isNull(segment.getVideo())
                    || Objects.isNull(segment.getVoice())
                    || Objects.isNull(segment.getSubtitle())
                    || !storyboardIds.add(segment.getStoryboardId())) {
                return false;
            }
        }
        return true;
    }

    private EpisodeTimelineResult toResult(RightHandEpisodeEditor editor, TimelineData timeline) {
        if (CollectionUtil.isNotEmpty(timeline.getSegments())) {
            for (TimelineSegment segment : timeline.getSegments()) {
                if (Objects.nonNull(segment.getVideo())
                        && StrUtil.isNotBlank(segment.getVideo().getUrl())) {
                    segment.getVideo()
                            .setUrl(mediaUrlResolver.toFullUrl(
                                    segment.getVideo().getUrl()));
                }
                if (Objects.nonNull(segment.getVoice())
                        && StrUtil.isNotBlank(segment.getVoice().getUrl())) {
                    segment.getVoice()
                            .setUrl(mediaUrlResolver.toFullUrl(
                                    segment.getVoice().getUrl()));
                }
            }
        }
        if (Objects.nonNull(timeline.getBgm())
                && StrUtil.isNotBlank(timeline.getBgm().getUrl())) {
            timeline.getBgm()
                    .setUrl(mediaUrlResolver.toFullUrl(timeline.getBgm().getUrl()));
        }

        EpisodeTimelineResult result = new EpisodeTimelineResult();
        result.setEpisodeEditorId(editor.getId());
        result.setProjectId(editor.getProjectId());
        result.setEpisodeId(editor.getEpisodeId());
        result.setExportStatus(editor.getExportStatus());
        result.setExportProgress(editor.getExportProgress());
        result.setFinalVideoUrl(editor.getFinalVideoUrl());
        result.setErrorMsg(editor.getErrorMsg());
        result.setTimeline(timeline);
        return result;
    }

    private Integer clampVolume(Integer volume, int defaultValue) {
        return clampInt(volume, VOLUME_MIN, VOLUME_MAX, defaultValue);
    }

    private Integer clampInt(Integer value, int min, int max, int defaultValue) {
        if (Objects.isNull(value)) {
            return defaultValue;
        }
        return Math.max(min, Math.min(max, value));
    }

    private BigDecimal clampDecimal(BigDecimal value, BigDecimal min, BigDecimal max) {
        if (Objects.isNull(value)) {
            return null;
        }
        return value.max(min).min(max);
    }

    private double nonNegative(Double seconds) {
        return Objects.isNull(seconds) || seconds < 0 ? 0.0 : seconds;
    }
}
