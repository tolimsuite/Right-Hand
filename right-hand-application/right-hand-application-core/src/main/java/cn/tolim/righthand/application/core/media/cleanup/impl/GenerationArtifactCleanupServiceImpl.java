package cn.tolim.righthand.application.core.media.cleanup.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.tolim.righthand.application.core.media.cleanup.IGenerationArtifactCleanupService;
import cn.tolim.righthand.application.core.media.cleanup.IMediaOssCleanupService;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.service.IRightHandAudioRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenRecordService;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class GenerationArtifactCleanupServiceImpl implements IGenerationArtifactCleanupService {
    @Autowired
    private IRightHandGenRecordService rightHandGenRecordService;

    @Autowired
    private IRightHandAudioRecordService rightHandAudioRecordService;

    @Autowired
    private IMediaOssCleanupService mediaOssCleanupService;

    @Override
    public void cleanupByStoryboardIds(Collection<Long> storyboardIds) {
        if (CollectionUtil.isEmpty(storyboardIds)) {
            return;
        }
        List<RightHandGenRecord> genRecords = rightHandGenRecordService.list(Wrappers.<RightHandGenRecord>lambdaQuery()
                .select(RightHandGenRecord::getId, RightHandGenRecord::getFileUrl)
                .in(RightHandGenRecord::getStoryboardId, storyboardIds));
        List<RightHandAudioRecord> audioRecords =
                rightHandAudioRecordService.list(Wrappers.<RightHandAudioRecord>lambdaQuery()
                        .select(
                                RightHandAudioRecord::getId,
                                RightHandAudioRecord::getAudioUrl,
                                RightHandAudioRecord::getSyncVideoUrl)
                        .in(RightHandAudioRecord::getStoryboardId, storyboardIds));
        deleteThenCleanup(genRecords, audioRecords, "storyboardIds=" + storyboardIds);
    }

    @Override
    public void cleanupByEpisode(Long projectId, Long episodeId) {
        if (Objects.isNull(projectId) || Objects.isNull(episodeId)) {
            return;
        }
        List<RightHandGenRecord> genRecords = rightHandGenRecordService.list(Wrappers.<RightHandGenRecord>lambdaQuery()
                .select(RightHandGenRecord::getId, RightHandGenRecord::getFileUrl)
                .eq(RightHandGenRecord::getProjectId, projectId)
                .eq(RightHandGenRecord::getEpisodeId, episodeId));
        List<RightHandAudioRecord> audioRecords =
                rightHandAudioRecordService.list(Wrappers.<RightHandAudioRecord>lambdaQuery()
                        .select(
                                RightHandAudioRecord::getId,
                                RightHandAudioRecord::getAudioUrl,
                                RightHandAudioRecord::getSyncVideoUrl)
                        .eq(RightHandAudioRecord::getProjectId, projectId)
                        .eq(RightHandAudioRecord::getEpisodeId, episodeId));
        deleteThenCleanup(genRecords, audioRecords, "projectId=" + projectId + ",episodeId=" + episodeId);
    }

    @Override
    public void cleanupByProject(Long projectId) {
        if (Objects.isNull(projectId)) {
            return;
        }
        List<RightHandGenRecord> genRecords = rightHandGenRecordService.list(Wrappers.<RightHandGenRecord>lambdaQuery()
                .select(RightHandGenRecord::getId, RightHandGenRecord::getFileUrl)
                .eq(RightHandGenRecord::getProjectId, projectId));
        List<RightHandAudioRecord> audioRecords =
                rightHandAudioRecordService.list(Wrappers.<RightHandAudioRecord>lambdaQuery()
                        .select(
                                RightHandAudioRecord::getId,
                                RightHandAudioRecord::getAudioUrl,
                                RightHandAudioRecord::getSyncVideoUrl)
                        .eq(RightHandAudioRecord::getProjectId, projectId));
        deleteThenCleanup(genRecords, audioRecords, "projectId=" + projectId);
    }

    private void deleteThenCleanup(
            List<RightHandGenRecord> genRecords, List<RightHandAudioRecord> audioRecords, String scopeDesc) {
        if (CollectionUtil.isEmpty(genRecords) && CollectionUtil.isEmpty(audioRecords)) {
            return;
        }
        List<String> fileUrls = new ArrayList<>();
        if (CollectionUtil.isNotEmpty(genRecords)) {
            List<Long> genIds = new ArrayList<>(genRecords.size());
            for (RightHandGenRecord r : genRecords) {
                genIds.add(r.getId());
                fileUrls.add(r.getFileUrl());
            }
            rightHandGenRecordService.removeByIds(genIds);
        }
        if (CollectionUtil.isNotEmpty(audioRecords)) {
            List<Long> audioIds = new ArrayList<>(audioRecords.size());
            for (RightHandAudioRecord a : audioRecords) {
                audioIds.add(a.getId());
                fileUrls.add(a.getAudioUrl());
                fileUrls.add(a.getSyncVideoUrl());
            }
            rightHandAudioRecordService.removeByIds(audioIds);
        }
        mediaOssCleanupService.cleanupFiles(fileUrls);
        log.info(Messages.get(
                "log.application_core.media.cleanup.impl.generation_artifact_cleanup_service_impl.1",
                scopeDesc,
                CollectionUtil.isEmpty(genRecords) ? 0 : genRecords.size(),
                CollectionUtil.isEmpty(audioRecords) ? 0 : audioRecords.size()));
    }
}
