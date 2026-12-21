package cn.tolim.righthand.application.core.projectgenconfig.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.agent.IRightHandAgentService;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.application.core.model.service.IAiModelBusinessService;
import cn.tolim.righthand.application.core.model.vo.AiModelVO;
import cn.tolim.righthand.application.core.model.vo.CapabilityVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAgent;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandProjectGenConfig;
import cn.tolim.righthand.application.core.platform.mapper.RightHandProjectGenConfigMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.projectgenconfig.enums.ProjectGenConfigScene;
import cn.tolim.righthand.application.core.projectgenconfig.matrix.GenAgentMatrixResult;
import cn.tolim.righthand.application.core.projectgenconfig.matrix.IGenAgentMatrixResolver;
import cn.tolim.righthand.application.core.projectgenconfig.service.IProjectGenConfigResolver;
import cn.tolim.righthand.application.core.projectgenconfig.service.ResolvedSceneConfig;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class ProjectGenConfigResolverImpl implements IProjectGenConfigResolver {
    private static final String DEL_FLAG_NORMAL = "0";

    private static final String MODE_PERFORMANCE = "performance";
    private static final String DEFAULT_MODE = "economy";

    private static final String PROJECT_TYPE_MOVIE = "movie";

    private static final String SCRIPT_TYPE_DEFAULT = "plot";

    private static final String DEFAULT_CHARACTER_CARD_ASPECT_RATIO = "16:9";

    private static final ObjectMapper OBJECT_MAPPER =
            new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    @Autowired
    private RightHandProjectGenConfigMapper projectGenConfigMapper;

    @Autowired
    private IRightHandComicProjectService projectService;

    @Autowired
    private IRightHandComicEpisodeService rightHandComicEpisodeService;

    @Autowired
    private IRightHandAgentService rightHandAgentService;

    @Autowired
    private IAiModelBusinessService aiModelBusinessService;

    @Autowired
    private IAiModelConfigService aiModelConfigService;

    @Autowired
    private IGenAgentMatrixResolver genAgentMatrixResolver;

    @Override
    public ResolvedSceneConfig resolve(
            Long projectId,
            Long userId,
            ProjectGenConfigScene scene,
            String requestedAgentCode,
            String requestedModelCode,
            String requestedResolution,
            String requestedAspectRatio) {
        return resolve(
                projectId,
                null,
                userId,
                scene,
                requestedAgentCode,
                requestedModelCode,
                requestedResolution,
                requestedAspectRatio);
    }

    @Override
    public ResolvedSceneConfig resolve(
            Long projectId,
            Long episodeId,
            Long userId,
            ProjectGenConfigScene scene,
            String requestedAgentCode,
            String requestedModelCode,
            String requestedResolution,
            String requestedAspectRatio) {
        if (Objects.isNull(scene)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.1",
                    projectId,
                    userId));
            throw new ServiceException(Messages.get("error.application_core.director.director_recording_service.4"));
        }

        String sceneCode = scene.getSceneCode();

        RightHandComicProject project = loadProject(projectId);
        String strategy = resolveStrategy(project);
        String scriptType = (Objects.nonNull(project) && StrUtil.isNotBlank(project.getScriptType()))
                ? project.getScriptType().trim()
                : SCRIPT_TYPE_DEFAULT;
        String creationMode = resolveCreationMode(project, episodeId, userId);

        GenAgentMatrixResult matrix = genAgentMatrixResolver.resolve(sceneCode, creationMode, scriptType, strategy);

        String agentCode = StrUtil.trim(requestedAgentCode);
        String modelCode = StrUtil.trim(requestedModelCode);
        String resolution = StrUtil.trim(requestedResolution);
        String aspectRatio = StrUtil.trim(requestedAspectRatio);
        boolean modelExplicit = StrUtil.isNotBlank(modelCode);
        boolean resolutionExplicit = StrUtil.isNotBlank(resolution);
        boolean aspectRatioExplicit = StrUtil.isNotBlank(aspectRatio);

        if (isAnyKeyBlank(scene, agentCode, modelCode, resolution, aspectRatio)) {
            RightHandProjectGenConfig saved = loadProjectConfig(projectId, userId, sceneCode);
            if (saved != null) {
                if (StrUtil.isBlank(agentCode)) {
                    agentCode = StrUtil.trim(saved.getAgentCode());
                }
                if (StrUtil.isBlank(modelCode)) {
                    modelCode = StrUtil.trim(saved.getModelCode());
                }
                if (scene.isNeedResolution() && StrUtil.isBlank(resolution)) {
                    resolution = StrUtil.trim(saved.getResolution());
                }
                if (scene.isNeedAspectRatio() && StrUtil.isBlank(aspectRatio)) {
                    aspectRatio = StrUtil.trim(saved.getAspectRatio());
                }
            }
        }

        if (isAnyKeyBlank(scene, agentCode, modelCode, resolution, aspectRatio)
                && matrix != null
                && matrix.isConfigured()) {
            if (StrUtil.isBlank(agentCode)) {
                agentCode = StrUtil.trim(matrix.getAgentCode());
            }
            if (StrUtil.isBlank(modelCode)) {
                modelCode = StrUtil.trim(matrix.getModelCode());
            }
            if (scene.isNeedResolution() && StrUtil.isBlank(resolution)) {
                resolution = StrUtil.trim(matrix.getResolution());
            }
            if (scene.isNeedAspectRatio() && StrUtil.isBlank(aspectRatio)) {
                aspectRatio = StrUtil.trim(matrix.getAspectRatio());
            }
        }

        if (StrUtil.isBlank(agentCode)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.2",
                    projectId,
                    userId,
                    sceneCode));
            throw new ServiceException(Messages.get(
                    "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.1"));
        }
        if (StrUtil.isBlank(modelCode)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.3",
                    projectId,
                    userId,
                    sceneCode,
                    agentCode));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.2"));
        }
        RightHandAgent agent = rightHandAgentService.getByAgentCode(agentCode);
        if (Objects.isNull(agent)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.4",
                    projectId,
                    sceneCode,
                    agentCode));
            throw new ServiceException(Messages.get(
                    "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.2"));
        }
        if (!Objects.equals(1, agent.getStatus())) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.5",
                    projectId,
                    sceneCode,
                    agentCode,
                    agent.getStatus()));
            throw new ServiceException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.3"));
        }
        if (!Objects.equals(sceneCode, agent.getBizCategoryCode())) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.6",
                    projectId,
                    sceneCode,
                    agentCode,
                    agent.getBizCategoryCode()));
            throw new ServiceException(Messages.get(
                    "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.3"));
        }

        final String finalAgentCode = agentCode;
        if (!genAgentMatrixResolver.isAgentAllowed(sceneCode, creationMode, scriptType, finalAgentCode)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.7",
                    projectId,
                    sceneCode,
                    creationMode,
                    scriptType,
                    strategy,
                    finalAgentCode));
            throw new ServiceException(Messages.get(
                    "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.4"));
        }

        List<AiModelVO> pool = aiModelBusinessService.listAvailableModelsByFuncCode(sceneCode);
        if (CollectionUtil.isEmpty(pool)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.8",
                    projectId,
                    sceneCode));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.2"));
        }
        modelCode = cn.tolim.righthand.application.core.model.definition.ModelReferences.canonicalCode(pool, modelCode);
        final String finalModelCode = modelCode;
        boolean inPool = pool.stream().anyMatch(m -> Objects.equals(finalModelCode, m.getModelCode()));
        if (!inPool) {
            if (modelExplicit) {
                log.error(Messages.get(
                        "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.9",
                        projectId,
                        sceneCode,
                        modelCode,
                        pool.size()));
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.6"));
            }
            String fallbackModelCode = resolveAvailableModelCode(matrix, pool);
            log.warn(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.10",
                    projectId,
                    sceneCode,
                    modelCode,
                    fallbackModelCode));
            modelCode = fallbackModelCode;
            if (!resolutionExplicit) {
                resolution = null;
            }
            if (!aspectRatioExplicit) {
                String matrixAspectRatio = Objects.nonNull(matrix) ? StrUtil.trim(matrix.getAspectRatio()) : null;
                aspectRatio = Objects.equals(ProjectGenConfigScene.CHARACTER_CARD_IMAGE, scene)
                        ? StrUtil.blankToDefault(matrixAspectRatio, DEFAULT_CHARACTER_CARD_ASPECT_RATIO)
                        : null;
            }
        }

        if (Objects.equals(ProjectGenConfigScene.CHARACTER_CARD_IMAGE, scene) && StrUtil.isBlank(aspectRatio)) {
            aspectRatio = DEFAULT_CHARACTER_CARD_ASPECT_RATIO;
        }

        AiModelConfigVo modelConfig = aiModelConfigService.selectForBusiness(modelCode, sceneCode, null);
        if (Objects.isNull(modelConfig)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.11",
                    projectId,
                    sceneCode,
                    modelCode));
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"));
        }
        if (!Objects.equals(scene.getModelType(), modelConfig.getModelType())) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.12",
                    projectId,
                    sceneCode,
                    modelCode,
                    scene.getModelType(),
                    modelConfig.getModelType()));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.3"));
        }

        if (scene.isImageScene()) {
            parseCapability(modelConfig.getCapabilityJson());
            List<String> sizeOptions = ModelCapabilityResolver.readImageSceneOptions(
                    modelConfig, scene.getCapabilityScene(), ModelCapabilityResolver.KEY_SIZE_OPTIONS);
            List<String> aspectRatioOptions = ModelCapabilityResolver.readImageSceneOptions(
                    modelConfig, scene.getCapabilityScene(), ModelCapabilityResolver.KEY_ASPECT_RATIO_OPTIONS);
            boolean supportsAspectRatio = Boolean.TRUE.equals(modelConfig.getSupportsAspectRatio());
            if (!resolutionExplicit) {
                resolution = ModelCapabilityResolver.coerceImageSceneSize(
                        modelConfig, scene.getCapabilityScene(), resolution);
            }
            if (!supportsAspectRatio) {
                aspectRatio = null;
            } else if (!aspectRatioExplicit) {
                aspectRatio = ModelCapabilityResolver.coerceImageSceneAspectRatio(
                        modelConfig, scene.getCapabilityScene(), aspectRatio);
            }
            if (scene.isNeedResolution() && StrUtil.isBlank(resolution)) {
                log.error(Messages.get(
                        "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.13",
                        projectId,
                        userId,
                        sceneCode,
                        modelCode));
                throw new ServiceException(Messages.get(
                        "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.5"));
            }
            if (scene.isNeedAspectRatio() && supportsAspectRatio && StrUtil.isBlank(aspectRatio)) {
                log.error(Messages.get(
                        "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.14",
                        projectId,
                        userId,
                        sceneCode,
                        modelCode));
                throw new ServiceException(Messages.get(
                        "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.6"));
            }
            if (scene.isNeedResolution() && !optionHit(resolution, sizeOptions)) {
                log.error(Messages.get(
                        "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.15",
                        projectId,
                        sceneCode,
                        modelCode,
                        resolution,
                        sizeOptions));
                throw new ServiceException(Messages.get(
                        "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.7"));
            }
            if (scene.isNeedAspectRatio() && supportsAspectRatio && !optionHit(aspectRatio, aspectRatioOptions)) {
                log.error(Messages.get(
                        "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.16",
                        projectId,
                        sceneCode,
                        modelCode,
                        aspectRatio,
                        aspectRatioOptions));
                throw new ServiceException(Messages.get(
                        "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.8"));
            }
        }

        log.info(Messages.get(
                "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.17",
                projectId,
                episodeId,
                userId,
                sceneCode,
                agentCode,
                modelCode,
                resolution,
                aspectRatio));

        return ResolvedSceneConfig.builder()
                .sceneCode(sceneCode)
                .agentCode(agentCode)
                .modelCode(modelCode)
                .resolution(scene.isNeedResolution() ? resolution : null)
                .aspectRatio(scene.isNeedAspectRatio() ? aspectRatio : null)
                .build();
    }

    private String resolveAvailableModelCode(GenAgentMatrixResult matrix, List<AiModelVO> pool) {
        String matrixModelCode = Objects.isNull(matrix) ? null : StrUtil.trim(matrix.getModelCode());
        if (StrUtil.isNotBlank(matrixModelCode)
                && pool.stream().anyMatch(model -> Objects.equals(matrixModelCode, model.getModelCode()))) {
            return matrixModelCode;
        }
        return pool.get(0).getModelCode();
    }

    private boolean isAnyKeyBlank(
            ProjectGenConfigScene scene, String agentCode, String modelCode, String resolution, String aspectRatio) {
        return StrUtil.isBlank(agentCode)
                || StrUtil.isBlank(modelCode)
                || (scene.isNeedResolution() && StrUtil.isBlank(resolution))
                || (scene.isNeedAspectRatio() && StrUtil.isBlank(aspectRatio));
    }

    private RightHandComicProject loadProject(Long projectId) {
        if (Objects.isNull(projectId)) {
            return null;
        }
        try {
            return projectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                    .select(
                            RightHandComicProject::getId,
                            RightHandComicProject::getDefaultGenMode,
                            RightHandComicProject::getProjectType,
                            RightHandComicProject::getDefaultCreationMode,
                            RightHandComicProject::getScriptType)
                    .eq(RightHandComicProject::getId, projectId));
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.18",
                    projectId,
                    e.getMessage()));
            return null;
        }
    }

    private String resolveStrategy(RightHandComicProject project) {
        if (Objects.isNull(project)) {
            return DEFAULT_MODE;
        }
        return Objects.equals(MODE_PERFORMANCE, project.getDefaultGenMode()) ? MODE_PERFORMANCE : DEFAULT_MODE;
    }

    private String resolveCreationMode(RightHandComicProject project, Long episodeId, Long userId) {
        if (Objects.isNull(project)) {
            return "";
        }
        if (!Objects.equals(PROJECT_TYPE_MOVIE, project.getProjectType()) && Objects.nonNull(episodeId)) {
            RightHandComicEpisode episode = rightHandComicEpisodeService
                    .list(Wrappers.<RightHandComicEpisode>lambdaQuery()
                            .eq(RightHandComicEpisode::getId, episodeId)
                            .eq(RightHandComicEpisode::getProjectId, project.getId())
                            .eq(RightHandComicEpisode::getUserId, userId)
                            .eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL)
                            .last("limit 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (Objects.nonNull(episode) && StrUtil.isNotBlank(episode.getCreationMode())) {
                return episode.getCreationMode().trim();
            }
            log.info(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.19",
                    project.getId(),
                    episodeId));
        }
        return StrUtil.trimToEmpty(project.getDefaultCreationMode());
    }

    private RightHandProjectGenConfig loadProjectConfig(Long projectId, Long userId, String sceneCode) {
        if (Objects.isNull(projectId) || Objects.isNull(userId) || StrUtil.isBlank(sceneCode)) {
            return null;
        }
        return projectGenConfigMapper
                .selectList(Wrappers.<RightHandProjectGenConfig>lambdaQuery()
                        .eq(RightHandProjectGenConfig::getProjectId, projectId)
                        .eq(RightHandProjectGenConfig::getUserId, userId)
                        .eq(RightHandProjectGenConfig::getSceneCode, sceneCode)
                        .eq(RightHandProjectGenConfig::getDelFlag, DEL_FLAG_NORMAL)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private CapabilityVO parseCapability(String capabilityJson) {
        if (StrUtil.isBlank(capabilityJson)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.20"));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.6"));
        }
        try {
            CapabilityVO capability = OBJECT_MAPPER.readValue(capabilityJson, CapabilityVO.class);
            if (Objects.isNull(capability)) {
                log.error(Messages.get(
                        "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.21"));
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.6"));
            }
            return capability;
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.22",
                    e.getMessage()));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.6"));
        }
    }

    private boolean optionHit(String value, List<String> options) {
        return Objects.nonNull(ModelCapabilityResolver.matchOption(options, value));
    }
}
