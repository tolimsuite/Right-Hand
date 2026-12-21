package cn.tolim.righthand.application.core.step.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.enums.CreationStepEnum;
import cn.tolim.righthand.application.core.enums.ProjectTypeEnum;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicScript;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicScriptService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.step.service.ICreationStepService;
import cn.tolim.righthand.application.core.step.vo.StepStatusVO;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class CreationStepServiceImpl implements ICreationStepService {

    private static final String DEL_FLAG_NORMAL = "0";

    @Autowired
    private IRightHandComicProjectService rightHandComicProjectService;

    @Autowired
    private IRightHandComicEpisodeService rightHandComicEpisodeService;

    @Autowired
    private IRightHandComicScriptService rightHandComicScriptService;

    @Autowired
    private IRightHandRolePropSceneService rpsService;

    @Autowired
    private IRightHandStoryboardService rightHandStoryboardService;

    @Override
    public StepStatusVO getStepStatus(Long projectId, Long episodeId, Long userId) {
        int currentStep = getCurrentStep(projectId, episodeId, userId);

        List<StepStatusVO.StepDetail> steps = new ArrayList<>();
        for (CreationStepEnum stepEnum : CreationStepEnum.values()) {
            int stepVal = stepEnum.getValue();
            if (stepVal < 1) {
                continue;
            }
            String status;
            if (stepVal < currentStep) {
                status = "completed";
            } else if (stepVal == currentStep) {
                status = "current";
            } else {
                status = "waiting";
            }
            steps.add(StepStatusVO.StepDetail.builder()
                    .step(stepVal)
                    .name(stepEnum.getDesc())
                    .status(status)
                    .build());
        }

        return StepStatusVO.builder().currentStep(currentStep).steps(steps).build();
    }

    @Override
    public void checkStepUnlocked(Long projectId, Long episodeId, Long userId, int requiredStep) {
        int currentStep = getCurrentStep(projectId, episodeId, userId);
        if (currentStep < requiredStep) {
            CreationStepEnum required = CreationStepEnum.getByValue(requiredStep);
            String stepName = (required != null) ? required.getDesc() : ("步骤" + requiredStep);
            CreationStepEnum prev = CreationStepEnum.getByValue(requiredStep - 1);
            String prevName = (prev != null) ? prev.getDesc() : ("步骤" + (requiredStep - 1));
            log.info(Messages.get(
                    "log.application_core.step.service.impl.creation_step_service_impl.1",
                    projectId,
                    episodeId,
                    currentStep,
                    requiredStep));
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.1"));
        }
    }

    @Override
    public void tryAdvanceStepQuietly(Long projectId, Long episodeId, Long userId, int completedStep) {
        try {
            tryAdvanceStep(projectId, episodeId, userId, completedStep);
        } catch (ServiceException e) {
            log.info(Messages.get(
                    "log.application_core.step.service.impl.creation_step_service_impl.2",
                    projectId,
                    episodeId,
                    completedStep,
                    e.getMessage()));
        }
    }

    @Override
    public void tryAdvanceStep(Long projectId, Long episodeId, Long userId, int completedStep) {
        RightHandComicProject project = getProjectWithCheck(projectId, userId);
        boolean isMovie = Objects.equals(ProjectTypeEnum.MOVIE.getValue(), project.getProjectType());

        if (isMovie) {
            tryAdvanceMovieStep(projectId, userId, completedStep);
        } else {
            tryAdvanceSeriesStep(projectId, episodeId, userId, completedStep);
        }
    }

    private void tryAdvanceSeriesStep(Long projectId, Long episodeId, Long userId, int completedStep) {
        if (Objects.isNull(episodeId) || episodeId <= 0) {
            log.error(Messages.get("log.application_core.step.service.impl.creation_step_service_impl.3", projectId));
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.2"));
        }

        RightHandComicEpisode episode = getEpisodeWithCheck(episodeId, projectId, userId);
        int currentStep = episode.getCurrentStep() != null ? episode.getCurrentStep() : 1;
        currentStep = Math.max(currentStep, 1);

        if (currentStep > completedStep) {
            log.info(Messages.get(
                    "log.application_core.step.service.impl.creation_step_service_impl.4",
                    projectId,
                    episodeId,
                    currentStep,
                    completedStep));
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.3"));
        }

        if (currentStep != completedStep) {
            log.info(Messages.get(
                    "log.application_core.step.service.impl.creation_step_service_impl.5",
                    projectId,
                    episodeId,
                    currentStep,
                    completedStep));
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.4"));
        }

        checkSeriesStepCompletionOrThrow(projectId, episodeId, userId, completedStep);
        int nextStep = Math.min(completedStep + 1, CreationStepEnum.PREVIEW.getValue());
        episode.setCurrentStep(nextStep);
        episode.setUpdateTime(DateUtils.getNowDate());
        rightHandComicEpisodeService.updateById(episode);
        log.info(Messages.get(
                "log.application_core.step.service.impl.creation_step_service_impl.6",
                projectId,
                episodeId,
                completedStep,
                nextStep));
    }

    private void tryAdvanceMovieStep(Long projectId, Long userId, int completedStep) {
        RightHandComicProject project = getProjectWithCheck(projectId, userId);
        int currentStep = project.getCurrentStep() != null ? project.getCurrentStep() : 1;
        currentStep = Math.max(currentStep, 1);

        if (currentStep > completedStep) {
            log.info(Messages.get(
                    "log.application_core.step.service.impl.creation_step_service_impl.7",
                    projectId,
                    currentStep,
                    completedStep));
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.3"));
        }

        if (currentStep != completedStep) {
            log.info(Messages.get(
                    "log.application_core.step.service.impl.creation_step_service_impl.8",
                    projectId,
                    currentStep,
                    completedStep));
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.4"));
        }

        checkMovieStepCompletionOrThrow(projectId, userId, completedStep);
        int nextStep = Math.min(completedStep + 1, CreationStepEnum.PREVIEW.getValue());
        project.setCurrentStep(nextStep);
        project.setUpdateTime(DateUtils.getNowDate());
        rightHandComicProjectService.updateById(project);
        log.info(Messages.get(
                "log.application_core.step.service.impl.creation_step_service_impl.9",
                projectId,
                completedStep,
                nextStep));
    }

    private int getCurrentStep(Long projectId, Long episodeId, Long userId) {
        RightHandComicProject project = getProjectWithCheck(projectId, userId);
        boolean isMovie = Objects.equals(ProjectTypeEnum.MOVIE.getValue(), project.getProjectType());

        if (isMovie) {
            int step = project.getCurrentStep() != null ? project.getCurrentStep() : 1;
            return Math.max(step, 1);
        } else {
            if (Objects.isNull(episodeId) || episodeId <= 0) {
                log.error(
                        Messages.get("log.application_core.step.service.impl.creation_step_service_impl.3", projectId));
                throw new ServiceException(
                        Messages.get("error.application_core.step.service.impl.creation_step_service_impl.2"));
            }
            RightHandComicEpisode episode = getEpisodeWithCheck(episodeId, projectId, userId);
            int step = episode.getCurrentStep() != null ? episode.getCurrentStep() : 1;
            return Math.max(step, 1);
        }
    }

    private void checkSeriesStepCompletionOrThrow(Long projectId, Long episodeId, Long userId, int step) {
        switch (step) {
            case 1:
                checkSeriesGlobalSettingOrThrow(projectId);
                break;
            case 2:
                checkSeriesScriptOrThrow(projectId, episodeId, userId);
                break;
            case 3:
                checkSeriesAssetOrThrow(projectId, episodeId, userId);
                break;
            case 4:
                checkSeriesStoryboardOrThrow(projectId, episodeId, userId);
                break;
            case 5:
                checkSeriesVideoSelectedOrThrow(projectId, episodeId, userId);
                break;
            case 6:
                checkSeriesAudioSelectedOrThrow(projectId, episodeId, userId);
                break;
            case 7:
                break;
            default:
                throw new ServiceException(
                        Messages.get("error.application_core.step.service.impl.creation_step_service_impl.5"));
        }
    }

    private void checkSeriesGlobalSettingOrThrow(Long projectId) {
        RightHandComicProject project = rightHandComicProjectService.getById(projectId);
        if (Objects.isNull(project)) {
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        if (StrUtil.isBlank(project.getAspectRatio())) {
            throw new ServiceException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.6"));
        }
        if (StrUtil.isBlank(project.getScriptType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.7"));
        }
        if (StrUtil.isBlank(project.getVideoStyleType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.6"));
        }
    }

    private void checkSeriesScriptOrThrow(Long projectId, Long episodeId, Long userId) {
        LambdaQueryWrapper<RightHandComicScript> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandComicScript::getProjectId, projectId)
                .eq(RightHandComicScript::getEpisodeId, episodeId)
                .eq(RightHandComicScript::getUserId, userId)
                .eq(RightHandComicScript::getDelFlag, DEL_FLAG_NORMAL)
                .isNotNull(RightHandComicScript::getOriginalText)
                .ne(RightHandComicScript::getOriginalText, "")
                .last("LIMIT 1");
        if (rightHandComicScriptService.count(wrapper) == 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.7"));
        }
    }

    private void checkSeriesAssetOrThrow(Long projectId, Long episodeId, Long userId) {
        if (Objects.isNull(rpsService
                .list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                        .select(RightHandRolePropScene::getId)
                        .eq(RightHandRolePropScene::getProjectId, projectId)
                        .eq(RightHandRolePropScene::getUserId, userId)
                        .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL)
                        .eq(RightHandRolePropScene::getAssetType, "character")
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null))) {
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.8"));
        }
        boolean hasProjectScene = Objects.nonNull(rpsService
                .list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                        .select(RightHandRolePropScene::getId)
                        .eq(RightHandRolePropScene::getProjectId, projectId)
                        .eq(RightHandRolePropScene::getUserId, userId)
                        .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL)
                        .eq(RightHandRolePropScene::getAssetType, "scene")
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null));
        if (!hasProjectScene) {
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.9"));
        }
    }

    private void checkSeriesStoryboardOrThrow(Long projectId, Long episodeId, Long userId) {
        LambdaQueryWrapper<RightHandStoryboard> totalWrapper = Wrappers.lambdaQuery();
        totalWrapper
                .eq(RightHandStoryboard::getProjectId, projectId)
                .eq(RightHandStoryboard::getEpisodeId, episodeId)
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
        long total = rightHandStoryboardService.count(totalWrapper);
        if (total == 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.10"));
        }
    }

    private void checkSeriesVideoSelectedOrThrow(Long projectId, Long episodeId, Long userId) {
        LambdaQueryWrapper<RightHandStoryboard> totalWrapper = Wrappers.lambdaQuery();
        totalWrapper
                .eq(RightHandStoryboard::getProjectId, projectId)
                .eq(RightHandStoryboard::getEpisodeId, episodeId)
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
        long total = rightHandStoryboardService.count(totalWrapper);
        if (total == 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.10"));
        }
    }

    private void checkSeriesAudioSelectedOrThrow(Long projectId, Long episodeId, Long userId) {
        LambdaQueryWrapper<RightHandStoryboard> totalWrapper = Wrappers.lambdaQuery();
        totalWrapper
                .eq(RightHandStoryboard::getProjectId, projectId)
                .eq(RightHandStoryboard::getEpisodeId, episodeId)
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
        long total = rightHandStoryboardService.count(totalWrapper);
        if (total == 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.10"));
        }
    }

    private void checkMovieStepCompletionOrThrow(Long projectId, Long userId, int step) {
        switch (step) {
            case 1:
                checkMovieGlobalSettingOrThrow(projectId);
                break;
            case 2:
                checkMovieScriptOrThrow(projectId, userId);
                break;
            case 3:
                checkMovieAssetOrThrow(projectId, userId);
                break;
            case 4:
                checkMovieStoryboardOrThrow(projectId, userId);
                break;
            case 5:
                checkMovieVideoSelectedOrThrow(projectId, userId);
                break;
            case 6:
                checkMovieAudioSelectedOrThrow(projectId, userId);
                break;
            case 7:
                break;
            default:
                throw new ServiceException(
                        Messages.get("error.application_core.step.service.impl.creation_step_service_impl.5"));
        }
    }

    private void checkMovieGlobalSettingOrThrow(Long projectId) {
        RightHandComicProject project = rightHandComicProjectService.getById(projectId);
        if (Objects.isNull(project)) {
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        if (StrUtil.isBlank(project.getAspectRatio())) {
            throw new ServiceException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.6"));
        }
        if (StrUtil.isBlank(project.getScriptType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.7"));
        }
    }

    private void checkMovieScriptOrThrow(Long projectId, Long userId) {
        LambdaQueryWrapper<RightHandComicScript> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandComicScript::getProjectId, projectId)
                .eq(RightHandComicScript::getEpisodeId, 0L)
                .eq(RightHandComicScript::getUserId, userId)
                .eq(RightHandComicScript::getDelFlag, DEL_FLAG_NORMAL)
                .isNotNull(RightHandComicScript::getOriginalText)
                .ne(RightHandComicScript::getOriginalText, "")
                .last("LIMIT 1");
        if (rightHandComicScriptService.count(wrapper) == 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.7"));
        }
    }

    private void checkMovieAssetOrThrow(Long projectId, Long userId) {
        if (Objects.isNull(rpsService
                .list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                        .select(RightHandRolePropScene::getId)
                        .eq(RightHandRolePropScene::getProjectId, projectId)
                        .eq(RightHandRolePropScene::getEpisodeId, 0L)
                        .eq(RightHandRolePropScene::getUserId, userId)
                        .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL)
                        .eq(RightHandRolePropScene::getAssetType, "character")
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null))) {
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.8"));
        }
        if (Objects.isNull(rpsService
                .list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                        .select(RightHandRolePropScene::getId)
                        .eq(RightHandRolePropScene::getProjectId, projectId)
                        .eq(RightHandRolePropScene::getEpisodeId, 0L)
                        .eq(RightHandRolePropScene::getUserId, userId)
                        .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL)
                        .eq(RightHandRolePropScene::getAssetType, "scene")
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null))) {
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.9"));
        }
    }

    private void checkMovieStoryboardOrThrow(Long projectId, Long userId) {
        LambdaQueryWrapper<RightHandStoryboard> totalWrapper = Wrappers.lambdaQuery();
        totalWrapper
                .eq(RightHandStoryboard::getProjectId, projectId)
                .eq(RightHandStoryboard::getEpisodeId, 0L)
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
        long total = rightHandStoryboardService.count(totalWrapper);
        if (total == 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.10"));
        }
    }

    private void checkMovieVideoSelectedOrThrow(Long projectId, Long userId) {
        LambdaQueryWrapper<RightHandStoryboard> totalWrapper = Wrappers.lambdaQuery();
        totalWrapper
                .eq(RightHandStoryboard::getProjectId, projectId)
                .eq(RightHandStoryboard::getEpisodeId, 0L)
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
        long total = rightHandStoryboardService.count(totalWrapper);
        if (total == 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.10"));
        }
    }

    private void checkMovieAudioSelectedOrThrow(Long projectId, Long userId) {
        LambdaQueryWrapper<RightHandStoryboard> totalWrapper = Wrappers.lambdaQuery();
        totalWrapper
                .eq(RightHandStoryboard::getProjectId, projectId)
                .eq(RightHandStoryboard::getEpisodeId, 0L)
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
        long total = rightHandStoryboardService.count(totalWrapper);
        if (total == 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.step.service.impl.creation_step_service_impl.10"));
        }
    }

    private RightHandComicProject getProjectWithCheck(Long projectId, Long userId) {
        RightHandComicProject project = rightHandComicProjectService.getById(projectId);
        if (Objects.isNull(project) || !Objects.equals(DEL_FLAG_NORMAL, project.getDelFlag())) {
            log.error(Messages.get("log.application_core.step.service.impl.creation_step_service_impl.10", projectId));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        if (!Objects.equals(project.getUserId(), userId)) {
            log.error(Messages.get(
                    "log.application_core.step.service.impl.creation_step_service_impl.11", projectId, userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.episode_final_video_download_service_impl.4"));
        }
        return project;
    }

    private RightHandComicEpisode getEpisodeWithCheck(Long episodeId, Long projectId, Long userId) {
        LambdaQueryWrapper<RightHandComicEpisode> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandComicEpisode::getId, episodeId);
        wrapper.eq(RightHandComicEpisode::getProjectId, projectId);
        wrapper.eq(RightHandComicEpisode::getUserId, userId);
        wrapper.eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL);
        RightHandComicEpisode episode = rightHandComicEpisodeService.getOne(wrapper);
        if (Objects.isNull(episode)) {
            log.error(Messages.get(
                    "log.application_core.step.service.impl.creation_step_service_impl.12",
                    episodeId,
                    projectId,
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.12"));
        }
        return episode;
    }
}
