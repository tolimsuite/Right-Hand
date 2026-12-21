package cn.tolim.righthand.application.core.projectgenconfig.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.agent.IRightHandAgentService;
import cn.tolim.righthand.application.core.agent.vo.AgentInfoVO;
import cn.tolim.righthand.application.core.agent.vo.AgentListGroupVO;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.application.core.model.service.IAiModelBusinessService;
import cn.tolim.righthand.application.core.model.util.AiModelClientDisplaySorter;
import cn.tolim.righthand.application.core.model.vo.AiModelVO;
import cn.tolim.righthand.application.core.model.vo.CapabilityVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAgent;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandProjectGenConfig;
import cn.tolim.righthand.application.core.platform.mapper.RightHandProjectGenConfigMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.support.GenerationBindingGuard;
import cn.tolim.righthand.application.core.projectgenconfig.dto.ProjectGenConfigItem;
import cn.tolim.righthand.application.core.projectgenconfig.dto.SaveProjectGenConfigRequest;
import cn.tolim.righthand.application.core.projectgenconfig.enums.ProjectGenConfigScene;
import cn.tolim.righthand.application.core.projectgenconfig.matrix.GenAgentMatrixResult;
import cn.tolim.righthand.application.core.projectgenconfig.matrix.IGenAgentMatrixResolver;
import cn.tolim.righthand.application.core.projectgenconfig.service.IProjectGenConfigService;
import cn.tolim.righthand.application.core.projectgenconfig.vo.ProjectGenConfigVO;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class ProjectGenConfigServiceImpl implements IProjectGenConfigService {
    private static final String DEL_FLAG_NORMAL = "0";

    private static final String SCRIPT_TYPE_DEFAULT = "plot";

    private static final String PROJECT_TYPE_MOVIE = "movie";

    private static final String MODE_ECONOMY = "economy";
    private static final String MODE_PERFORMANCE = "performance";
    private static final String DEFAULT_MODE = MODE_ECONOMY;

    private static final String SOURCE_PROJECT = "project";
    private static final String SOURCE_DEFAULT = "default";
    private static final String SOURCE_NONE = "none";

    private static final String DEFAULT_CHARACTER_CARD_ASPECT_RATIO = "16:9";

    private static final ObjectMapper OBJECT_MAPPER =
            new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    @Autowired
    private RightHandProjectGenConfigMapper projectGenConfigMapper;

    @Autowired
    private GenerationBindingGuard bindingGuard;

    @Autowired
    private IRightHandComicProjectService projectService;

    @Autowired
    private IRightHandAgentService rightHandAgentService;

    @Autowired
    private IAiModelBusinessService aiModelBusinessService;

    @Autowired
    private IAiModelConfigService aiModelConfigService;

    @Autowired
    private IGenAgentMatrixResolver genAgentMatrixResolver;

    @Autowired
    private IRightHandComicEpisodeService rightHandComicEpisodeService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<ProjectGenConfigVO> saveConfig(SaveProjectGenConfigRequest request, Long userId) {
        Long projectId = request.getProjectId();
        RightHandComicProject project = assertProjectOwnership(projectId, userId);

        List<ProjectGenConfigItem> configs = request.getConfigs();
        if (CollectionUtil.isEmpty(configs)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.1",
                    projectId,
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.1"));
        }

        List<RightHandProjectGenConfig> toPersist = new ArrayList<>();
        for (ProjectGenConfigItem item : configs) {
            toPersist.add(validateItem(projectId, userId, item));
        }

        String operator = currentOperator(userId);
        bindingGuard.lock(
                toPersist.stream().map(RightHandProjectGenConfig::getModelCode).toList(),
                toPersist.stream().map(RightHandProjectGenConfig::getAgentCode).toList());
        List<ProjectGenConfigVO> result = new ArrayList<>();
        for (RightHandProjectGenConfig entity : toPersist) {
            upsert(entity, operator);
            result.add(toVO(entity, SOURCE_PROJECT));
        }
        log.info(Messages.get(
                "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.2",
                projectId,
                userId,
                result.size()));
        return result;
    }

    @Override
    public List<ProjectGenConfigVO> listConfig(Long projectId, Long episodeId, Long userId) {
        RightHandComicProject project = assertProjectOwnership(projectId, userId);
        String mode = normalizeMode(project.getDefaultGenMode());
        String scriptType = StrUtil.isBlank(project.getScriptType())
                ? SCRIPT_TYPE_DEFAULT
                : project.getScriptType().trim();
        String creationMode = resolveCreationMode(project, episodeId, userId);

        Map<String, RightHandProjectGenConfig> savedMap = loadProjectConfigs(projectId, userId);

        List<ProjectGenConfigVO> result = new ArrayList<>(ProjectGenConfigScene.values().length);
        for (ProjectGenConfigScene scene : ProjectGenConfigScene.values()) {
            String sceneCode = scene.getSceneCode();
            GenAgentMatrixResult matrix = genAgentMatrixResolver.resolve(sceneCode, creationMode, scriptType, mode);
            if (!matrix.isConfigured()) {
                continue;
            }
            RightHandProjectGenConfig saved = savedMap.get(sceneCode);
            ProjectGenConfigVO vo;
            if (Objects.nonNull(saved)) {
                vo = toVO(saved, SOURCE_PROJECT);
            } else if (StrUtil.isNotBlank(matrix.getAgentCode())) {
                vo = ProjectGenConfigVO.builder()
                        .sceneCode(sceneCode)
                        .agentCode(matrix.getAgentCode())
                        .modelCode(matrix.getModelCode())
                        .resolution(scene.isNeedResolution() ? matrix.getResolution() : null)
                        .aspectRatio(scene.isNeedAspectRatio() ? matrix.getAspectRatio() : null)
                        .source(SOURCE_DEFAULT)
                        .mode(mode)
                        .build();
            } else {
                vo = noneVO(scene);
            }
            vo.setAgentPool(matrix.getAgentPool());
            vo.setApplicable(true);
            List<AiModelVO> availableModels = aiModelBusinessService.listAvailableModelsByFuncCode(sceneCode);
            repairUnavailableModel(vo, matrix, mode, availableModels);
            applyCharacterCardDefaultAspectRatio(vo, scene);
            normalizeImageSceneConfig(vo, scene);
            vo.setAvailableModels(AiModelClientDisplaySorter.sortedModels(availableModels));
            result.add(vo);
        }

        fillAgentOptions(result);
        return result;
    }

    private void fillAgentOptions(List<ProjectGenConfigVO> result) {
        if (CollectionUtil.isEmpty(result)) {
            return;
        }
        List<String> sceneCodes =
                result.stream().map(ProjectGenConfigVO::getSceneCode).collect(Collectors.toList());
        Map<String, Map<String, AgentInfoVO>> sceneAgentMap = new HashMap<>();
        for (AgentListGroupVO group : rightHandAgentService.listEnabledAgentsGroupedForClient(sceneCodes)) {
            Map<String, AgentInfoVO> byCode = new HashMap<>();
            if (CollectionUtil.isNotEmpty(group.getAgents())) {
                for (AgentInfoVO a : group.getAgents()) {
                    byCode.put(a.getAgentCode(), a);
                }
            }
            sceneAgentMap.put(group.getBizCategoryCode(), byCode);
        }
        for (ProjectGenConfigVO vo : result) {
            Map<String, AgentInfoVO> byCode = sceneAgentMap.getOrDefault(vo.getSceneCode(), Collections.emptyMap());
            List<AgentInfoVO> options = new ArrayList<>();
            if (CollectionUtil.isNotEmpty(vo.getAgentPool())) {
                for (String code : vo.getAgentPool()) {
                    AgentInfoVO a = byCode.get(code);
                    if (Objects.nonNull(a)) {
                        options.add(a);
                    }
                }
            }
            AgentInfoVO selectedAgent = byCode.get(vo.getAgentCode());
            vo.setAgentIconUrl(Objects.isNull(selectedAgent) ? null : selectedAgent.getIconUrl());
            vo.setAgentOptions(options);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int clearProjectConfig(Long projectId, Long userId) {
        if (Objects.isNull(projectId) || Objects.isNull(userId)) {
            return 0;
        }
        int rows = projectGenConfigMapper.delete(Wrappers.<RightHandProjectGenConfig>lambdaQuery()
                .eq(RightHandProjectGenConfig::getProjectId, projectId)
                .eq(RightHandProjectGenConfig::getUserId, userId));
        log.info(Messages.get(
                "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.3",
                projectId,
                userId,
                rows));
        return rows;
    }

    private Map<String, RightHandProjectGenConfig> loadProjectConfigs(Long projectId, Long userId) {
        List<RightHandProjectGenConfig> rows =
                projectGenConfigMapper.selectList(Wrappers.<RightHandProjectGenConfig>lambdaQuery()
                        .eq(RightHandProjectGenConfig::getProjectId, projectId)
                        .eq(RightHandProjectGenConfig::getUserId, userId)
                        .eq(RightHandProjectGenConfig::getDelFlag, DEL_FLAG_NORMAL));
        if (CollectionUtil.isEmpty(rows)) {
            return Collections.emptyMap();
        }
        return rows.stream().collect(Collectors.toMap(RightHandProjectGenConfig::getSceneCode, r -> r, (a, b) -> b));
    }

    private String normalizeMode(String mode) {
        if (Objects.equals(MODE_PERFORMANCE, mode)) {
            return MODE_PERFORMANCE;
        }
        return DEFAULT_MODE;
    }

    private String resolveCreationMode(RightHandComicProject project, Long episodeId, Long userId) {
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

    private RightHandComicProject assertProjectOwnership(Long projectId, Long userId) {
        if (Objects.isNull(projectId)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.4", userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.2"));
        }
        RightHandComicProject project = projectService.selectRightHandComicProjectById(projectId);
        if (Objects.isNull(project) || !Objects.equals(DEL_FLAG_NORMAL, project.getDelFlag())) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.5",
                    projectId,
                    userId));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        if (!Objects.equals(userId, project.getUserId())) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.6",
                    projectId,
                    project.getUserId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.2"));
        }
        return project;
    }

    private RightHandProjectGenConfig validateItem(Long projectId, Long userId, ProjectGenConfigItem item) {
        if (Objects.isNull(item)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.7",
                    projectId,
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.3"));
        }
        String sceneCode = StrUtil.trim(item.getSceneCode());
        ProjectGenConfigScene scene = ProjectGenConfigScene.fromCode(sceneCode);
        if (Objects.isNull(scene)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.8",
                    projectId,
                    item.getSceneCode()));
            throw new ServiceException(Messages.get("error.application_core.director.director_recording_service.4"));
        }

        String agentCode = StrUtil.trim(item.getAgentCode());
        String modelCode = StrUtil.trim(item.getModelCode());
        String resolution = StrUtil.trim(item.getResolution());
        String aspectRatio = StrUtil.trim(item.getAspectRatio());
        if (StrUtil.isBlank(agentCode) || StrUtil.isBlank(modelCode)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.9",
                    projectId,
                    sceneCode,
                    agentCode,
                    modelCode));
            throw new ServiceException(Messages.get("error.application_core.common.error.rule.error_rule_service.1"));
        }
        if (scene.isNeedResolution() && StrUtil.isBlank(resolution)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.10",
                    projectId,
                    sceneCode,
                    modelCode));
            throw new ServiceException(Messages.get("error.application_core.common.error.rule.error_rule_service.1"));
        }
        RightHandAgent agent = rightHandAgentService.getByAgentCode(agentCode);
        if (Objects.isNull(agent)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.11",
                    projectId,
                    sceneCode,
                    agentCode));
            throw new ServiceException(Messages.get(
                    "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.2"));
        }
        if (!Objects.equals(1, agent.getStatus())) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.12",
                    projectId,
                    sceneCode,
                    agentCode,
                    agent.getStatus()));
            throw new ServiceException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.3"));
        }
        if (!Objects.equals(sceneCode, agent.getBizCategoryCode())) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.13",
                    projectId,
                    sceneCode,
                    agentCode,
                    agent.getBizCategoryCode()));
            throw new ServiceException(Messages.get(
                    "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.3"));
        }

        if (!genAgentMatrixResolver.isAgentInScenePool(sceneCode, agentCode)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.14",
                    projectId,
                    sceneCode,
                    agentCode));
            throw new ServiceException(Messages.get(
                    "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.4"));
        }

        List<AiModelVO> pool = aiModelBusinessService.listAvailableModelsByFuncCode(sceneCode);
        if (CollectionUtil.isEmpty(pool)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.15",
                    projectId,
                    sceneCode));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.2"));
        }
        String canonicalModelCode =
                cn.tolim.righthand.application.core.model.definition.ModelReferences.canonicalCode(pool, modelCode);
        boolean inPool = pool.stream().anyMatch(m -> Objects.equals(canonicalModelCode, m.getModelCode()));
        if (!inPool) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.16",
                    projectId,
                    sceneCode,
                    modelCode,
                    pool.size()));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.6"));
        }

        boolean supportsAspectRatio = false;
        if (scene.isImageScene()) {
            supportsAspectRatio =
                    validateImageCapability(projectId, scene, canonicalModelCode, resolution, aspectRatio);
        }

        RightHandProjectGenConfig entity = new RightHandProjectGenConfig();
        entity.setProjectId(projectId);
        entity.setUserId(userId);
        entity.setSceneCode(sceneCode);
        entity.setAgentCode(agentCode);
        entity.setModelCode(canonicalModelCode);
        entity.setResolution(scene.isNeedResolution() ? resolution : null);
        entity.setAspectRatio(scene.isNeedAspectRatio() && supportsAspectRatio ? aspectRatio : null);
        entity.setDelFlag(DEL_FLAG_NORMAL);
        return entity;
    }

    private boolean validateImageCapability(
            Long projectId, ProjectGenConfigScene scene, String modelCode, String resolution, String aspectRatio) {
        AiModelConfigVo modelConfig = aiModelConfigService.selectForBusiness(modelCode, scene.getSceneCode(), null);
        if (Objects.isNull(modelConfig)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.17",
                    projectId,
                    scene.getSceneCode(),
                    modelCode));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.6"));
        }
        parseCapability(modelConfig.getCapabilityJson());
        List<String> sizeOptions = ModelCapabilityResolver.readImageSceneOptions(
                modelConfig, scene.getCapabilityScene(), ModelCapabilityResolver.KEY_SIZE_OPTIONS);
        List<String> aspectRatioOptions = ModelCapabilityResolver.readImageSceneOptions(
                modelConfig, scene.getCapabilityScene(), ModelCapabilityResolver.KEY_ASPECT_RATIO_OPTIONS);

        if (scene.isNeedResolution() && !optionHit(resolution, sizeOptions)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.18",
                    projectId,
                    scene.getSceneCode(),
                    modelCode,
                    resolution,
                    sizeOptions));
            throw new ServiceException(Messages.get(
                    "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.7"));
        }
        boolean supportsAspectRatio = Boolean.TRUE.equals(modelConfig.getSupportsAspectRatio());
        if (scene.isNeedAspectRatio() && supportsAspectRatio && StrUtil.isBlank(aspectRatio)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.19",
                    projectId,
                    scene.getSceneCode(),
                    modelCode));
            throw new ServiceException(Messages.get("error.application_core.common.error.rule.error_rule_service.1"));
        }
        if (scene.isNeedAspectRatio() && supportsAspectRatio && !optionHit(aspectRatio, aspectRatioOptions)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.20",
                    projectId,
                    scene.getSceneCode(),
                    modelCode,
                    aspectRatio,
                    aspectRatioOptions));
            throw new ServiceException(Messages.get(
                    "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.8"));
        }
        return supportsAspectRatio;
    }

    private CapabilityVO parseCapability(String capabilityJson) {
        if (StrUtil.isBlank(capabilityJson)) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.21"));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.6"));
        }
        try {
            CapabilityVO capability = OBJECT_MAPPER.readValue(capabilityJson, CapabilityVO.class);
            if (Objects.isNull(capability)) {
                log.error(Messages.get(
                        "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.22"));
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.6"));
            }
            return capability;
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.23",
                    e.getMessage()));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.6"));
        }
    }

    private boolean optionHit(String value, List<String> options) {
        return Objects.nonNull(ModelCapabilityResolver.matchOption(options, value));
    }

    private void normalizeImageSceneConfig(ProjectGenConfigVO vo, ProjectGenConfigScene scene) {
        if (!scene.isImageScene() || Objects.isNull(vo) || StrUtil.isBlank(vo.getModelCode())) {
            return;
        }
        AiModelConfigVo modelConfig =
                aiModelConfigService.selectForBusiness(vo.getModelCode(), scene.getSceneCode(), null);
        if (Objects.isNull(modelConfig)) {
            return;
        }
        if (scene.isNeedResolution()) {
            vo.setResolution(ModelCapabilityResolver.coerceImageSceneSize(
                    modelConfig, scene.getCapabilityScene(), vo.getResolution()));
        }
        if (scene.isNeedAspectRatio() && Boolean.TRUE.equals(modelConfig.getSupportsAspectRatio())) {
            vo.setAspectRatio(ModelCapabilityResolver.coerceImageSceneAspectRatio(
                    modelConfig, scene.getCapabilityScene(), vo.getAspectRatio()));
        } else {
            vo.setAspectRatio(null);
        }
    }

    private void applyCharacterCardDefaultAspectRatio(ProjectGenConfigVO vo, ProjectGenConfigScene scene) {
        if (Objects.equals(ProjectGenConfigScene.CHARACTER_CARD_IMAGE, scene)
                && Objects.nonNull(vo)
                && StrUtil.isBlank(vo.getAspectRatio())
                && StrUtil.isNotBlank(vo.getModelCode())) {
            vo.setAspectRatio(DEFAULT_CHARACTER_CARD_ASPECT_RATIO);
        }
    }

    private void repairUnavailableModel(
            ProjectGenConfigVO vo, GenAgentMatrixResult matrix, String mode, List<AiModelVO> availableModels) {
        if (Objects.isNull(vo)) {
            return;
        }
        if (CollectionUtil.isEmpty(availableModels)) {
            if (StrUtil.isNotBlank(vo.getModelCode())) {
                log.warn(Messages.get(
                        "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.24",
                        vo.getSceneCode(),
                        vo.getModelCode()));
            }
            vo.setModelCode(null);
            vo.setResolution(null);
            vo.setAspectRatio(null);
            vo.setSource(SOURCE_NONE);
            vo.setMode(null);
            return;
        }
        vo.setModelCode(cn.tolim.righthand.application.core.model.definition.ModelReferences.canonicalCode(
                availableModels, vo.getModelCode()));
        boolean currentAvailable =
                availableModels.stream().anyMatch(model -> Objects.equals(vo.getModelCode(), model.getModelCode()));
        if (currentAvailable) {
            return;
        }
        String matrixModelCode = Objects.isNull(matrix) ? null : StrUtil.trim(matrix.getModelCode());
        String fallbackModelCode = availableModels.stream()
                .map(AiModelVO::getModelCode)
                .filter(code -> Objects.equals(code, matrixModelCode))
                .findFirst()
                .orElse(availableModels.get(0).getModelCode());
        log.warn(Messages.get(
                "log.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.25",
                vo.getSceneCode(),
                vo.getModelCode(),
                fallbackModelCode));
        vo.setModelCode(fallbackModelCode);
        vo.setResolution(null);
        vo.setAspectRatio(null);
        vo.setSource(SOURCE_DEFAULT);
        vo.setMode(mode);
    }

    private void upsert(RightHandProjectGenConfig entity, String operator) {
        entity.setCreateBy(operator);
        entity.setCreateTime(DateUtils.getNowDate());
        entity.setUpdateBy(operator);
        entity.setUpdateTime(DateUtils.getNowDate());
        entity.setDelFlag(DEL_FLAG_NORMAL);
        projectGenConfigMapper.upsertByUniqueKey(entity);
    }

    private ProjectGenConfigVO noneVO(ProjectGenConfigScene scene) {
        return ProjectGenConfigVO.builder()
                .sceneCode(scene.getSceneCode())
                .source(SOURCE_NONE)
                .build();
    }

    private ProjectGenConfigVO toVO(RightHandProjectGenConfig entity, String source) {
        return ProjectGenConfigVO.builder()
                .sceneCode(entity.getSceneCode())
                .agentCode(entity.getAgentCode())
                .modelCode(entity.getModelCode())
                .resolution(entity.getResolution())
                .aspectRatio(entity.getAspectRatio())
                .source(source)
                .build();
    }

    private String currentOperator(Long userId) {
        try {
            String username = SecurityUtils.getUsername();
            return StrUtil.isBlank(username) ? String.valueOf(userId) : username;
        } catch (Exception e) {
            return String.valueOf(userId);
        }
    }
}
