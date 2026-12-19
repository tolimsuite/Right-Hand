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
            log.error("项目配置解析失败: scene 为空, projectId={}, userId={}", projectId, userId);
            throw new ServiceException("场景不可用");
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
            log.error("项目配置解析失败: 智能体未配置, projectId={}, userId={}, sceneCode={}", projectId, userId, sceneCode);
            throw new ServiceException("智能体未配置");
        }
        if (StrUtil.isBlank(modelCode)) {
            log.error(
                    "项目配置解析失败: 模型未配置, projectId={}, userId={}, sceneCode={}, agentCode={}",
                    projectId,
                    userId,
                    sceneCode,
                    agentCode);
            throw new ServiceException("模型未配置");
        }
        RightHandAgent agent = rightHandAgentService.getByAgentCode(agentCode);
        if (Objects.isNull(agent)) {
            log.error("项目配置解析失败: 智能体不存在或停用, projectId={}, sceneCode={}, agentCode={}", projectId, sceneCode, agentCode);
            throw new ServiceException("智能体不可用");
        }
        if (!Objects.equals(1, agent.getStatus())) {
            log.error(
                    "项目配置解析失败: 智能体已停用, projectId={}, sceneCode={}, agentCode={}, status={}",
                    projectId,
                    sceneCode,
                    agentCode,
                    agent.getStatus());
            throw new ServiceException("智能体停用");
        }
        if (!Objects.equals(sceneCode, agent.getBizCategoryCode())) {
            log.error(
                    "项目配置解析失败: 智能体业务分类不符, projectId={}, sceneCode={}, agentCode={}, bizCategoryCode={}",
                    projectId,
                    sceneCode,
                    agentCode,
                    agent.getBizCategoryCode());
            throw new ServiceException("智能体不匹配");
        }

        final String finalAgentCode = agentCode;
        if (!genAgentMatrixResolver.isAgentAllowed(sceneCode, creationMode, scriptType, finalAgentCode)) {
            log.error(
                    "项目配置解析失败: 智能体不在可选池, projectId={}, sceneCode={}, creationMode={}, scriptType={}, strategy={}, agentCode={}",
                    projectId,
                    sceneCode,
                    creationMode,
                    scriptType,
                    strategy,
                    finalAgentCode);
            throw new ServiceException("暂不可用");
        }

        List<AiModelVO> pool = aiModelBusinessService.listAvailableModelsByFuncCode(sceneCode);
        if (CollectionUtil.isEmpty(pool)) {
            log.error("项目配置解析失败: 模型池未配置, projectId={}, sceneCode={}", projectId, sceneCode);
            throw new ServiceException("模型未配置");
        }
        modelCode = cn.tolim.righthand.application.core.model.definition.ModelReferences.canonicalCode(pool, modelCode);
        final String finalModelCode = modelCode;
        boolean inPool = pool.stream().anyMatch(m -> Objects.equals(finalModelCode, m.getModelCode()));
        if (!inPool) {
            if (modelExplicit) {
                log.error(
                        "项目配置解析失败: 显式模型不在可选池内, projectId={}, sceneCode={}, modelCode={}, poolSize={}",
                        projectId,
                        sceneCode,
                        modelCode,
                        pool.size());
                throw new ServiceException("模型不支持");
            }
            String fallbackModelCode = resolveAvailableModelCode(matrix, pool);
            log.warn(
                    "项目存量模型已停用或移出模型池，回退可用模型: projectId={}, sceneCode={}, oldModel={}, newModel={}",
                    projectId,
                    sceneCode,
                    modelCode,
                    fallbackModelCode);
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
            log.error("项目配置解析失败: 模型不存在, projectId={}, sceneCode={}, modelCode={}", projectId, sceneCode, modelCode);
            throw new ServiceException("模型不存在");
        }
        if (!Objects.equals(scene.getModelType(), modelConfig.getModelType())) {
            log.error(
                    "项目配置解析失败: 模型类型不符, projectId={}, sceneCode={}, modelCode={}, expected={}, actual={}",
                    projectId,
                    sceneCode,
                    modelCode,
                    scene.getModelType(),
                    modelConfig.getModelType());
            throw new ServiceException("模型不可用");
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
                log.error(
                        "项目配置解析失败: 清晰度未配置, projectId={}, userId={}, sceneCode={}, modelCode={}",
                        projectId,
                        userId,
                        sceneCode,
                        modelCode);
                throw new ServiceException("清晰度未配置");
            }
            if (scene.isNeedAspectRatio() && supportsAspectRatio && StrUtil.isBlank(aspectRatio)) {
                log.error(
                        "项目配置解析失败: 比例未配置, projectId={}, userId={}, sceneCode={}, modelCode={}",
                        projectId,
                        userId,
                        sceneCode,
                        modelCode);
                throw new ServiceException("画面比例未配置");
            }
            if (scene.isNeedResolution() && !optionHit(resolution, sizeOptions)) {
                log.error(
                        "项目配置解析失败: 清晰度不在模型能力内, projectId={}, sceneCode={}, modelCode={}, resolution={}, sizeOptions={}",
                        projectId,
                        sceneCode,
                        modelCode,
                        resolution,
                        sizeOptions);
                throw new ServiceException("清晰度不支持");
            }
            if (scene.isNeedAspectRatio() && supportsAspectRatio && !optionHit(aspectRatio, aspectRatioOptions)) {
                log.error(
                        "项目配置解析失败: 比例不在模型能力内, projectId={}, sceneCode={}, modelCode={}, aspectRatio={}, aspectRatioOptions={}",
                        projectId,
                        sceneCode,
                        modelCode,
                        aspectRatio,
                        aspectRatioOptions);
                throw new ServiceException("画面比例不符");
            }
        }

        log.info(
                "项目配置解析成功: projectId={}, episodeId={}, userId={}, sceneCode={}, agentCode={}, modelCode={}, resolution={}, aspectRatio={}",
                projectId,
                episodeId,
                userId,
                sceneCode,
                agentCode,
                modelCode,
                resolution,
                aspectRatio);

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
            log.warn("项目查询失败，相关默认回退: projectId={}, err={}", projectId, e.getMessage());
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
            RightHandComicEpisode episode =
                    rightHandComicEpisodeService.getOne(Wrappers.<RightHandComicEpisode>lambdaQuery()
                            .eq(RightHandComicEpisode::getId, episodeId)
                            .eq(RightHandComicEpisode::getProjectId, project.getId())
                            .eq(RightHandComicEpisode::getUserId, userId)
                            .eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL)
                            .last("limit 1"));
            if (Objects.nonNull(episode) && StrUtil.isNotBlank(episode.getCreationMode())) {
                return episode.getCreationMode().trim();
            }
            log.info("剧集创作模式缺失或剧集无效，回退项目默认创作模式: projectId={}, episodeId={}", project.getId(), episodeId);
        }
        return StrUtil.trimToEmpty(project.getDefaultCreationMode());
    }

    private RightHandProjectGenConfig loadProjectConfig(Long projectId, Long userId, String sceneCode) {
        if (Objects.isNull(projectId) || Objects.isNull(userId) || StrUtil.isBlank(sceneCode)) {
            return null;
        }
        return projectGenConfigMapper.selectOne(Wrappers.<RightHandProjectGenConfig>lambdaQuery()
                .eq(RightHandProjectGenConfig::getProjectId, projectId)
                .eq(RightHandProjectGenConfig::getUserId, userId)
                .eq(RightHandProjectGenConfig::getSceneCode, sceneCode)
                .eq(RightHandProjectGenConfig::getDelFlag, DEL_FLAG_NORMAL)
                .last("limit 1"));
    }

    private CapabilityVO parseCapability(String capabilityJson) {
        if (StrUtil.isBlank(capabilityJson)) {
            log.error("项目配置解析失败: capabilityJson 为空");
            throw new ServiceException("模型不支持");
        }
        try {
            CapabilityVO capability = OBJECT_MAPPER.readValue(capabilityJson, CapabilityVO.class);
            if (Objects.isNull(capability)) {
                log.error("项目配置解析失败: capabilityJson 解析为空");
                throw new ServiceException("模型不支持");
            }
            return capability;
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("项目配置解析失败: capabilityJson 解析异常, err={}", e.getMessage());
            throw new ServiceException("模型不支持");
        }
    }

    private boolean optionHit(String value, List<String> options) {
        return Objects.nonNull(ModelCapabilityResolver.matchOption(options, value));
    }
}
