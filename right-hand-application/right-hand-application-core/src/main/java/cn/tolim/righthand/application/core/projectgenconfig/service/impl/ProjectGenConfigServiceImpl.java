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
            log.error("保存项目生成配置失败: 配置列表为空, projectId={}, userId={}", projectId, userId);
            throw new ServiceException("配置不能为空");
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
        log.info("保存项目生成配置成功: projectId={}, userId={}, sceneCount={}", projectId, userId, result.size());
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
        log.info("物理清空项目级生成配置: projectId={}, userId={}, rows={}", projectId, userId, rows);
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

    private RightHandComicProject assertProjectOwnership(Long projectId, Long userId) {
        if (Objects.isNull(projectId)) {
            log.error("项目生成配置校验失败: projectId 为空, userId={}", userId);
            throw new ServiceException("项目不能为空");
        }
        RightHandComicProject project = projectService.selectRightHandComicProjectById(projectId);
        if (Objects.isNull(project) || !Objects.equals(DEL_FLAG_NORMAL, project.getDelFlag())) {
            log.error("项目生成配置校验失败: 项目不存在或已删除, projectId={}, userId={}", projectId, userId);
            throw new ServiceException("项目不存在");
        }
        if (!Objects.equals(userId, project.getUserId())) {
            log.error(
                    "项目生成配置校验失败: 项目不属于当前用户, projectId={}, projectUserId={}, userId={}",
                    projectId,
                    project.getUserId(),
                    userId);
            throw new ServiceException("无权限");
        }
        return project;
    }

    private RightHandProjectGenConfig validateItem(Long projectId, Long userId, ProjectGenConfigItem item) {
        if (Objects.isNull(item)) {
            log.error("项目生成配置校验失败: 配置项为空, projectId={}, userId={}", projectId, userId);
            throw new ServiceException("配置异常");
        }
        String sceneCode = StrUtil.trim(item.getSceneCode());
        ProjectGenConfigScene scene = ProjectGenConfigScene.fromCode(sceneCode);
        if (Objects.isNull(scene)) {
            log.error("项目生成配置校验失败: 场景无效, projectId={}, sceneCode={}", projectId, item.getSceneCode());
            throw new ServiceException("场景不可用");
        }

        String agentCode = StrUtil.trim(item.getAgentCode());
        String modelCode = StrUtil.trim(item.getModelCode());
        String resolution = StrUtil.trim(item.getResolution());
        String aspectRatio = StrUtil.trim(item.getAspectRatio());
        if (StrUtil.isBlank(agentCode) || StrUtil.isBlank(modelCode)) {
            log.error(
                    "项目生成配置校验失败: 智能体或模型缺失, projectId={}, sceneCode={}, agentCode={}, modelCode={}",
                    projectId,
                    sceneCode,
                    agentCode,
                    modelCode);
            throw new ServiceException("参数缺失");
        }
        if (scene.isNeedResolution() && StrUtil.isBlank(resolution)) {
            log.error("项目生成配置校验失败: 清晰度缺失, projectId={}, sceneCode={}, modelCode={}", projectId, sceneCode, modelCode);
            throw new ServiceException("参数缺失");
        }
        RightHandAgent agent = rightHandAgentService.getByAgentCode(agentCode);
        if (Objects.isNull(agent)) {
            log.error(
                    "项目生成配置校验失败: 智能体不存在或停用, projectId={}, sceneCode={}, agentCode={}", projectId, sceneCode, agentCode);
            throw new ServiceException("智能体不可用");
        }
        if (!Objects.equals(1, agent.getStatus())) {
            log.error(
                    "项目生成配置校验失败: 智能体已停用, projectId={}, sceneCode={}, agentCode={}, status={}",
                    projectId,
                    sceneCode,
                    agentCode,
                    agent.getStatus());
            throw new ServiceException("智能体停用");
        }
        if (!Objects.equals(sceneCode, agent.getBizCategoryCode())) {
            log.error(
                    "项目生成配置校验失败: 智能体业务分类不符, projectId={}, sceneCode={}, agentCode={}, bizCategoryCode={}",
                    projectId,
                    sceneCode,
                    agentCode,
                    agent.getBizCategoryCode());
            throw new ServiceException("智能体不匹配");
        }

        if (!genAgentMatrixResolver.isAgentInScenePool(sceneCode, agentCode)) {
            log.error(
                    "项目生成配置校验失败: 智能体不在该场景候选, projectId={}, sceneCode={}, agentCode={}",
                    projectId,
                    sceneCode,
                    agentCode);
            throw new ServiceException("暂不可用");
        }

        List<AiModelVO> pool = aiModelBusinessService.listAvailableModelsByFuncCode(sceneCode);
        if (CollectionUtil.isEmpty(pool)) {
            log.error("项目生成配置校验失败: 模型池为空或未配置, projectId={}, sceneCode={}", projectId, sceneCode);
            throw new ServiceException("模型未配置");
        }
        String canonicalModelCode =
                cn.tolim.righthand.application.core.model.definition.ModelReferences.canonicalCode(pool, modelCode);
        boolean inPool = pool.stream().anyMatch(m -> Objects.equals(canonicalModelCode, m.getModelCode()));
        if (!inPool) {
            log.error(
                    "项目生成配置校验失败: 模型不在可选池内, projectId={}, sceneCode={}, modelCode={}, poolSize={}",
                    projectId,
                    sceneCode,
                    modelCode,
                    pool.size());
            throw new ServiceException("模型不支持");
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
            log.error(
                    "项目生成配置校验失败: 模型不存在, projectId={}, sceneCode={}, modelCode={}",
                    projectId,
                    scene.getSceneCode(),
                    modelCode);
            throw new ServiceException("模型不支持");
        }
        parseCapability(modelConfig.getCapabilityJson());
        List<String> sizeOptions = ModelCapabilityResolver.readImageSceneOptions(
                modelConfig, scene.getCapabilityScene(), ModelCapabilityResolver.KEY_SIZE_OPTIONS);
        List<String> aspectRatioOptions = ModelCapabilityResolver.readImageSceneOptions(
                modelConfig, scene.getCapabilityScene(), ModelCapabilityResolver.KEY_ASPECT_RATIO_OPTIONS);

        if (scene.isNeedResolution() && !optionHit(resolution, sizeOptions)) {
            log.error(
                    "项目生成配置校验失败: 清晰度不在模型能力内, projectId={}, sceneCode={}, modelCode={}, resolution={}, sizeOptions={}",
                    projectId,
                    scene.getSceneCode(),
                    modelCode,
                    resolution,
                    sizeOptions);
            throw new ServiceException("清晰度不支持");
        }
        boolean supportsAspectRatio = Boolean.TRUE.equals(modelConfig.getSupportsAspectRatio());
        if (scene.isNeedAspectRatio() && supportsAspectRatio && StrUtil.isBlank(aspectRatio)) {
            log.error(
                    "项目生成配置校验失败: 比例缺失, projectId={}, sceneCode={}, modelCode={}",
                    projectId,
                    scene.getSceneCode(),
                    modelCode);
            throw new ServiceException("参数缺失");
        }
        if (scene.isNeedAspectRatio() && supportsAspectRatio && !optionHit(aspectRatio, aspectRatioOptions)) {
            log.error(
                    "项目生成配置校验失败: 比例不在模型能力内, projectId={}, sceneCode={}, modelCode={}, aspectRatio={}, aspectRatioOptions={}",
                    projectId,
                    scene.getSceneCode(),
                    modelCode,
                    aspectRatio,
                    aspectRatioOptions);
            throw new ServiceException("画面比例不符");
        }
        return supportsAspectRatio;
    }

    private CapabilityVO parseCapability(String capabilityJson) {
        if (StrUtil.isBlank(capabilityJson)) {
            log.error("项目生成配置校验失败: capabilityJson 为空");
            throw new ServiceException("模型不支持");
        }
        try {
            CapabilityVO capability = OBJECT_MAPPER.readValue(capabilityJson, CapabilityVO.class);
            if (Objects.isNull(capability)) {
                log.error("项目生成配置校验失败: capabilityJson 解析为空");
                throw new ServiceException("模型不支持");
            }
            return capability;
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("项目生成配置校验失败: capabilityJson 解析异常, err={}", e.getMessage());
            throw new ServiceException("模型不支持");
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
                log.warn("项目配置场景无可用模型，GET 清除停用模型: sceneCode={}, oldModel={}", vo.getSceneCode(), vo.getModelCode());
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
        log.warn(
                "项目配置模型已停用或移出模型池，GET 回退可用模型: sceneCode={}, oldModel={}, newModel={}",
                vo.getSceneCode(),
                vo.getModelCode(),
                fallbackModelCode);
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
