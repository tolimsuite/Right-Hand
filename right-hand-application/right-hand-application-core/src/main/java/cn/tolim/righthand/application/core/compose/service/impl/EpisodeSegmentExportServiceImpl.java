package cn.tolim.righthand.application.core.compose.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.compose.dto.EpisodeSegmentVideoItem;
import cn.tolim.righthand.application.core.compose.dto.EpisodeSegmentVideosRequest;
import cn.tolim.righthand.application.core.compose.dto.EpisodeSegmentVideosResult;
import cn.tolim.righthand.application.core.compose.service.EpisodeSegmentExportService;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAudioRecordMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandGenRecordMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.voice.util.DialogueSubtitleFormatter;
import cn.tolim.righthand.application.core.voice.util.DialogueTextSanitizer;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class EpisodeSegmentExportServiceImpl implements EpisodeSegmentExportService {

    private static final String DEL_FLAG_NORMAL = "0";

    private final IRightHandStoryboardService rightHandStoryboardService;

    private final IRightHandComicProjectService rightHandComicProjectService;

    private final RightHandGenRecordMapper rightHandGenRecordMapper;

    private final RightHandAudioRecordMapper rightHandAudioRecordMapper;

    @Override
    public EpisodeSegmentVideosResult listSegmentVideos(EpisodeSegmentVideosRequest request) {
        if (Objects.isNull(request)
                || Objects.isNull(request.getProjectId())
                || Objects.isNull(request.getEpisodeId())) {
            log.error(Messages.get("log.application_core.compose.service.impl.episode_segment_export_service_impl.1"));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.2"));
        }
        Long userId = SecurityUtils.getUserId();
        RightHandComicProject project = rightHandComicProjectService.getById(request.getProjectId());
        if (Objects.isNull(project) || !Objects.equals(project.getUserId(), userId)) {
            log.error(Messages.get(
                    "log.application_core.compose.service.impl.episode_segment_export_service_impl.2",
                    request.getProjectId(),
                    userId));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }

        List<RightHandStoryboard> storyboards =
                rightHandStoryboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(
                                RightHandStoryboard::getId,
                                RightHandStoryboard::getSortOrder,
                                RightHandStoryboard::getTitle,
                                RightHandStoryboard::getDialogueText,
                                RightHandStoryboard::getFinalVideoId,
                                RightHandStoryboard::getFinalAudioId)
                        .eq(RightHandStoryboard::getProjectId, request.getProjectId())
                        .eq(RightHandStoryboard::getEpisodeId, request.getEpisodeId())
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByAsc(RightHandStoryboard::getSortOrder)
                        .orderByAsc(RightHandStoryboard::getId));

        EpisodeSegmentVideosResult result = new EpisodeSegmentVideosResult();
        result.setProjectId(request.getProjectId());
        result.setEpisodeId(request.getEpisodeId());
        result.setItems(new ArrayList<>());
        if (CollectionUtil.isEmpty(storyboards)) {
            result.setTotalSegments(0);
            result.setVideoReadyCount(0);
            result.setDubbedCount(0);
            return result;
        }

        Map<Long, RightHandGenRecord> videoById = loadFinalVideos(storyboards, userId);
        Map<Long, RightHandAudioRecord> audioBySb = loadAudioRecords(storyboards, userId);

        int videoReady = 0;
        int dubbed = 0;
        for (RightHandStoryboard sb : storyboards) {
            EpisodeSegmentVideoItem item = new EpisodeSegmentVideoItem();
            item.setStoryboardId(sb.getId());
            item.setSortOrder(
                    Objects.isNull(sb.getSortOrder()) ? null : sb.getSortOrder().intValue());
            item.setTitle(sb.getTitle());
            item.setSubtitle(DialogueSubtitleFormatter.format(sb.getDialogueText()));

            RightHandGenRecord video =
                    Objects.isNull(sb.getFinalVideoId()) ? null : videoById.get(sb.getFinalVideoId());
            if (Objects.nonNull(video)) {
                item.setGenRecordId(video.getId());
                item.setVideoUrl(video.getFileUrl());
                item.setVideoDurationSeconds(video.getVideoDuration());
                videoReady++;
            }
            RightHandAudioRecord audio = audioBySb.get(sb.getId());
            if (Objects.nonNull(audio)) {
                item.setAudioRecordId(audio.getId());
                item.setAudioUrl(audio.getAudioUrl());
                item.setAudioDurationMs(audio.getDurationMs());
                item.setLipSyncVideoUrl(StrUtil.isBlank(audio.getSyncVideoUrl()) ? null : audio.getSyncVideoUrl());
                dubbed++;
            }
            item.setHasDubbing(Objects.nonNull(audio));
            result.getItems().add(item);
        }
        result.setTotalSegments(storyboards.size());
        result.setVideoReadyCount(videoReady);
        result.setDubbedCount(dubbed);
        return result;
    }

    private Map<Long, RightHandGenRecord> loadFinalVideos(List<RightHandStoryboard> storyboards, Long userId) {
        Set<Long> finalVideoIds = new LinkedHashSet<>();
        for (RightHandStoryboard sb : storyboards) {
            if (Objects.nonNull(sb.getFinalVideoId())) {
                finalVideoIds.add(sb.getFinalVideoId());
            }
        }
        Map<Long, RightHandGenRecord> result = new HashMap<>();
        if (finalVideoIds.isEmpty()) {
            return result;
        }
        List<RightHandGenRecord> records = rightHandGenRecordMapper.selectList(new LambdaQueryWrapper<
                        RightHandGenRecord>()
                .select(RightHandGenRecord::getId, RightHandGenRecord::getFileUrl, RightHandGenRecord::getVideoDuration)
                .in(RightHandGenRecord::getId, finalVideoIds)
                .eq(RightHandGenRecord::getUserId, userId)
                .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                .isNotNull(RightHandGenRecord::getFileUrl));
        for (RightHandGenRecord record : records) {
            result.put(record.getId(), record);
        }
        return result;
    }

    private Map<Long, RightHandAudioRecord> loadAudioRecords(List<RightHandStoryboard> storyboards, Long userId) {
        Set<Long> storyboardIds = new LinkedHashSet<>();
        for (RightHandStoryboard sb : storyboards) {
            storyboardIds.add(sb.getId());
        }
        List<RightHandAudioRecord> records =
                rightHandAudioRecordMapper.selectList(new LambdaQueryWrapper<RightHandAudioRecord>()
                        .select(
                                RightHandAudioRecord::getId,
                                RightHandAudioRecord::getStoryboardId,
                                RightHandAudioRecord::getAudioUrl,
                                RightHandAudioRecord::getDurationMs,
                                RightHandAudioRecord::getSyncVideoUrl,
                                RightHandAudioRecord::getTtsText)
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
}
