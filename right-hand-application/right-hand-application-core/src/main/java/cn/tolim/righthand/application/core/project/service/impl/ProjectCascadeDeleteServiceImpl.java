package cn.tolim.righthand.application.core.project.service.impl;

import cn.tolim.righthand.application.core.media.cleanup.IGenerationArtifactCleanupService;
import cn.tolim.righthand.application.core.media.cleanup.IMediaOssCleanupService;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioAsset;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicScript;
import cn.tolim.righthand.application.core.platform.domain.RightHandEpisodeEditor;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneForm;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;
import cn.tolim.righthand.application.core.platform.domain.RightHandRoleVoiceBinding;
import cn.tolim.righthand.application.core.platform.domain.RightHandScenePlot;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.service.IRightHandAudioAssetService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicScriptService;
import cn.tolim.righthand.application.core.platform.service.IRightHandEpisodeEditorService;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormImageService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRoleVoiceBindingService;
import cn.tolim.righthand.application.core.platform.service.IRightHandScenePlotService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.project.service.IProjectCascadeDeleteService;
import cn.tolim.righthand.application.core.projectgenconfig.service.IProjectGenConfigService;
import cn.tolim.righthand.communal.event.ProjectCascadeDeletingEvent;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class ProjectCascadeDeleteServiceImpl implements IProjectCascadeDeleteService {
    @Autowired
    private IGenerationArtifactCleanupService generationArtifactCleanupService;

    @Autowired
    private IMediaOssCleanupService mediaOssCleanupService;

    @Autowired
    private IRightHandEpisodeEditorService rightHandEpisodeEditorService;

    @Autowired
    private IRightHandStoryboardService rightHandStoryboardService;

    @Autowired
    private IRightHandComicEpisodeService rightHandComicEpisodeService;

    @Autowired
    private IRightHandComicScriptService rightHandComicScriptService;

    @Autowired
    private IRightHandRolePropSceneFormImageService rpsFormImageService;

    @Autowired
    private IRightHandRolePropSceneFormService rpsFormService;

    @Autowired
    private IRightHandRolePropSceneService rpsService;

    @Autowired
    private IRightHandScenePlotService scenePlotService;

    @Autowired
    private IRightHandRoleVoiceBindingService roleVoiceBindingService;

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    @Autowired
    private IRightHandAudioAssetService audioAssetService;

    @Autowired
    private IProjectGenConfigService projectGenConfigService;

    @Autowired
    private IRightHandComicProjectService rightHandComicProjectService;

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteProjectCascade(Long projectId, Long userId) {
        if (Objects.isNull(projectId)) {
            return;
        }
        List<String> filesToClean = new ArrayList<>();

        generationArtifactCleanupService.cleanupByProject(projectId);

        List<RightHandEpisodeEditor> editors =
                rightHandEpisodeEditorService.list(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                        .select(
                                RightHandEpisodeEditor::getId,
                                RightHandEpisodeEditor::getFinalVideoUrl,
                                RightHandEpisodeEditor::getCoverUrl)
                        .eq(RightHandEpisodeEditor::getProjectId, projectId));
        if (!editors.isEmpty()) {
            for (RightHandEpisodeEditor editor : editors) {
                filesToClean.add(editor.getFinalVideoUrl());
                filesToClean.add(editor.getCoverUrl());
            }
            rightHandEpisodeEditorService.remove(
                    Wrappers.<RightHandEpisodeEditor>lambdaQuery().eq(RightHandEpisodeEditor::getProjectId, projectId));
        }

        rightHandStoryboardService.remove(
                Wrappers.<RightHandStoryboard>lambdaQuery().eq(RightHandStoryboard::getProjectId, projectId));

        List<RightHandComicEpisode> episodes =
                rightHandComicEpisodeService.list(Wrappers.<RightHandComicEpisode>lambdaQuery()
                        .select(RightHandComicEpisode::getId, RightHandComicEpisode::getComicCoverUrl)
                        .eq(RightHandComicEpisode::getProjectId, projectId));
        if (!episodes.isEmpty()) {
            for (RightHandComicEpisode ep : episodes) {
                filesToClean.add(ep.getComicCoverUrl());
            }
            rightHandComicEpisodeService.remove(
                    Wrappers.<RightHandComicEpisode>lambdaQuery().eq(RightHandComicEpisode::getProjectId, projectId));
        }

        rightHandComicScriptService.remove(
                Wrappers.<RightHandComicScript>lambdaQuery().eq(RightHandComicScript::getProjectId, projectId));

        List<RightHandRolePropSceneFormImage> formImages =
                rpsFormImageService.list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(RightHandRolePropSceneFormImage::getId, RightHandRolePropSceneFormImage::getImageUrl)
                        .eq(RightHandRolePropSceneFormImage::getProjectId, projectId));
        if (!formImages.isEmpty()) {
            for (RightHandRolePropSceneFormImage img : formImages) {
                filesToClean.add(img.getImageUrl());
            }
            rpsFormImageService.remove(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                    .eq(RightHandRolePropSceneFormImage::getProjectId, projectId));
        }

        rpsFormService.remove(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                .eq(RightHandRolePropSceneForm::getProjectId, projectId));
        rpsService.remove(
                Wrappers.<RightHandRolePropScene>lambdaQuery().eq(RightHandRolePropScene::getProjectId, projectId));
        scenePlotService.remove(
                Wrappers.<RightHandScenePlot>lambdaQuery().eq(RightHandScenePlot::getProjectId, projectId));
        roleVoiceBindingService.remove(Wrappers.<RightHandRoleVoiceBinding>lambdaQuery()
                .eq(RightHandRoleVoiceBinding::getProjectId, projectId));

        extractTaskService.remove(
                Wrappers.<RightHandExtractTask>lambdaQuery().eq(RightHandExtractTask::getProjectId, projectId));

        List<RightHandAudioAsset> audioAssets = audioAssetService.list(Wrappers.<RightHandAudioAsset>lambdaQuery()
                .select(RightHandAudioAsset::getId, RightHandAudioAsset::getAudioUrl)
                .eq(RightHandAudioAsset::getProjectId, projectId));
        if (!audioAssets.isEmpty()) {
            for (RightHandAudioAsset a : audioAssets) {
                filesToClean.add(a.getAudioUrl());
            }
            audioAssetService.remove(
                    Wrappers.<RightHandAudioAsset>lambdaQuery().eq(RightHandAudioAsset::getProjectId, projectId));
        }

        projectGenConfigService.clearProjectConfig(projectId, userId);

        RightHandComicProject project = rightHandComicProjectService.getById(projectId);
        if (Objects.nonNull(project)) {
            filesToClean.add(project.getCoverUrl());
        }
        applicationEventPublisher.publishEvent(new ProjectCascadeDeletingEvent(
                projectId, userId, Objects.isNull(project) ? null : project.getSourceSnapshotId()));
        rightHandComicProjectService.removeById(projectId);

        mediaOssCleanupService.cleanupFiles(filesToClean);

        log.info(Messages.get(
                "log.application_core.project.service.impl.project_cascade_delete_service_impl.1", projectId, userId));
    }
}
