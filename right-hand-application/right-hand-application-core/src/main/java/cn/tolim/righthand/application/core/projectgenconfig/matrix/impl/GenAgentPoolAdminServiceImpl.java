package cn.tolim.righthand.application.core.projectgenconfig.matrix.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.agent.IRightHandAgentService;
import cn.tolim.righthand.application.core.model.service.IAiModelBusinessService;
import cn.tolim.righthand.application.core.model.vo.AiModelVO;
import cn.tolim.righthand.application.core.model.vo.CapabilityVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAgent;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenAgentPool;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenAgentPoolService;
import cn.tolim.righthand.application.core.projectgenconfig.enums.ProjectGenConfigScene;
import cn.tolim.righthand.application.core.projectgenconfig.matrix.IGenAgentPoolAdminService;
import cn.tolim.righthand.application.core.projectgenconfig.matrix.dto.GenPoolSaveCellRequest;
import cn.tolim.righthand.application.core.projectgenconfig.matrix.vo.GenPoolCellVO;
import cn.tolim.righthand.application.core.projectgenconfig.matrix.vo.GenPoolModelOptionVO;
import cn.tolim.righthand.application.core.projectgenconfig.matrix.vo.GenPoolOptionsVO;
import cn.tolim.righthand.application.core.projectgenconfig.matrix.vo.SelectOption;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class GenAgentPoolAdminServiceImpl implements IGenAgentPoolAdminService {

    private static final String DEL_FLAG_NORMAL = "0";
    private static final String DEL_FLAG_DELETED = "1";
    private static final String STATUS_ENABLED = "0";
    private static final String IS_DEFAULT_YES = "1";
    private static final String IS_DEFAULT_NO = "0";
    private static final String STRATEGY_ECONOMY = "economy";
    private static final String STRATEGY_PERFORMANCE = "performance";
    private static final String AGENT_DEL_FLAG_NORMAL = "0";
    private static final Integer AGENT_STATUS_ENABLED = 1;

    @Autowired
    private IRightHandGenAgentPoolService rightHandGenAgentPoolService;

    @Autowired
    private IRightHandAgentService rightHandAgentService;

    @Autowired
    private IAiModelBusinessService aiModelBusinessService;

    @Override
    public GenPoolOptionsVO getOptions(String bizCategoryCode) {
        List<SelectOption> agents = new ArrayList<>();
        List<GenPoolModelOptionVO> models = new ArrayList<>();
        if (StrUtil.isNotBlank(bizCategoryCode)) {
            List<RightHandAgent> agentList = rightHandAgentService.list(Wrappers.<RightHandAgent>lambdaQuery()
                    .eq(RightHandAgent::getBizCategoryCode, bizCategoryCode)
                    .eq(RightHandAgent::getStatus, AGENT_STATUS_ENABLED)
                    .eq(RightHandAgent::getDelFlag, AGENT_DEL_FLAG_NORMAL)
                    .orderByAsc(RightHandAgent::getId));
            for (RightHandAgent a : agentList) {
                String label =
                        StrUtil.isBlank(a.getName()) ? a.getAgentCode() : (a.getName() + "（" + a.getAgentCode() + "）");
                agents.add(new SelectOption(a.getAgentCode(), label));
            }
            try {
                List<AiModelVO> modelList = aiModelBusinessService.listAvailableModelsByFuncCode(bizCategoryCode);
                if (CollectionUtil.isNotEmpty(modelList)) {
                    ProjectGenConfigScene scene = ProjectGenConfigScene.fromCode(bizCategoryCode);
                    for (AiModelVO m : modelList) {
                        String label = StrUtil.isBlank(m.getModelName())
                                ? m.getModelCode()
                                : (m.getModelName() + "（" + m.getModelCode() + "）");
                        models.add(buildModelOption(m, label, scene));
                    }
                }
            } catch (Exception e) {
                log.error(Messages.get(
                        "log.application_core.projectgenconfig.matrix.impl.gen_agent_pool_admin_service_impl.1",
                        bizCategoryCode,
                        e.getMessage()));
            }
        }
        return GenPoolOptionsVO.builder()
                .bizCategoryCode(bizCategoryCode)
                .agents(agents)
                .models(models)
                .build();
    }

    private GenPoolModelOptionVO buildModelOption(AiModelVO model, String label, ProjectGenConfigScene scene) {
        CapabilityVO capability = model.getCapability();
        Map<String, Object> sceneRule = null;
        if (Objects.nonNull(capability)
                && Objects.nonNull(scene)
                && StrUtil.isNotBlank(scene.getCapabilityScene())
                && Objects.nonNull(capability.getSceneRules())) {
            sceneRule = capability.getSceneRules().get(scene.getCapabilityScene());
        }
        List<String> sizeOptions = effectiveOptions(
                sceneRule, "sizeOptions", Objects.isNull(capability) ? null : capability.getSizeOptions());
        List<String> aspectRatioOptions = effectiveOptions(
                sceneRule,
                "aspectRatioOptions",
                Objects.isNull(capability) ? null : capability.getAspectRatioOptions());
        String defaultSize = effectiveText(
                sceneRule,
                "defaultSize",
                Objects.isNull(capability)
                        ? model.getDefaultSizeCode()
                        : StrUtil.blankToDefault(capability.getDefaultSize(), model.getDefaultSizeCode()));
        String defaultAspectRatio = effectiveText(
                sceneRule,
                "defaultAspectRatio",
                Objects.isNull(capability)
                        ? model.getDefaultAspectRatio()
                        : StrUtil.blankToDefault(capability.getDefaultAspectRatio(), model.getDefaultAspectRatio()));
        return GenPoolModelOptionVO.builder()
                .value(model.getModelCode())
                .label(label)
                .sizeOptions(sizeOptions)
                .aspectRatioOptions(aspectRatioOptions)
                .defaultSize(defaultSize)
                .defaultAspectRatio(defaultAspectRatio)
                .supportsSizePreset(effectiveBoolean(sceneRule, "supportsSizePreset", model.getSupportsSizePreset()))
                .supportsAspectRatio(effectiveBoolean(sceneRule, "supportsAspectRatio", model.getSupportsAspectRatio()))
                .build();
    }

    private List<String> effectiveOptions(Map<String, Object> sceneRule, String key, List<String> fallback) {
        Object value = Objects.isNull(sceneRule) ? null : sceneRule.get(key);
        if (value instanceof Iterable<?> iterable) {
            LinkedHashSet<String> options = new LinkedHashSet<>();
            for (Object item : iterable) {
                String option = StrUtil.trim(Objects.toString(item, null));
                if (StrUtil.isNotBlank(option)) {
                    options.add(option);
                }
            }
            if (CollectionUtil.isNotEmpty(options)) {
                return new ArrayList<>(options);
            }
        }
        return CollectionUtil.isEmpty(fallback) ? List.of() : new ArrayList<>(new LinkedHashSet<>(fallback));
    }

    private String effectiveText(Map<String, Object> sceneRule, String key, String fallback) {
        Object value = Objects.isNull(sceneRule) ? null : sceneRule.get(key);
        return StrUtil.blankToDefault(StrUtil.trim(Objects.toString(value, null)), fallback);
    }

    private Boolean effectiveBoolean(Map<String, Object> sceneRule, String key, Boolean fallback) {
        Object value = Objects.isNull(sceneRule) ? null : sceneRule.get(key);
        return value instanceof Boolean booleanValue ? booleanValue : Boolean.TRUE.equals(fallback);
    }

    @Override
    public List<GenPoolCellVO> listMatrix(String step) {
        LambdaQueryWrapper<RightHandGenAgentPool> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandGenAgentPool::getDelFlag, DEL_FLAG_NORMAL);
        if (StrUtil.isNotBlank(step)) {
            wrapper.eq(RightHandGenAgentPool::getStep, step);
        }
        wrapper.orderByAsc(RightHandGenAgentPool::getStep)
                .orderByAsc(RightHandGenAgentPool::getBizCategoryCode)
                .orderByAsc(RightHandGenAgentPool::getCreationMode)
                .orderByAsc(RightHandGenAgentPool::getScriptType)
                .orderByAsc(RightHandGenAgentPool::getSortOrder);
        List<RightHandGenAgentPool> rows = rightHandGenAgentPoolService.list(wrapper);

        Map<String, GenPoolCellVO.GenPoolCellVOBuilder> builderMap = new LinkedHashMap<>();
        Map<String, Set<String>> poolMap = new LinkedHashMap<>();
        for (RightHandGenAgentPool r : rows) {
            String key = String.join("|", r.getStep(), r.getBizCategoryCode(), r.getCreationMode(), r.getScriptType());
            GenPoolCellVO.GenPoolCellVOBuilder b = builderMap.computeIfAbsent(
                    key,
                    k -> GenPoolCellVO.builder()
                            .step(r.getStep())
                            .bizCategoryCode(r.getBizCategoryCode())
                            .creationMode(r.getCreationMode())
                            .scriptType(r.getScriptType()));
            Set<String> pool = poolMap.computeIfAbsent(key, k -> new LinkedHashSet<>());
            if (StrUtil.isNotBlank(r.getAgentCode())) {
                pool.add(r.getAgentCode());
            }
            boolean isDefault = IS_DEFAULT_YES.equals(r.getIsDefault());
            if (STRATEGY_ECONOMY.equals(r.getStrategy()) && isDefault) {
                b.economyAgent(r.getAgentCode())
                        .economyModel(r.getModelCode())
                        .economyResolution(r.getResolution())
                        .economyAspectRatio(r.getAspectRatio());
            } else if (STRATEGY_PERFORMANCE.equals(r.getStrategy()) && isDefault) {
                b.performanceAgent(r.getAgentCode())
                        .performanceModel(r.getModelCode())
                        .performanceResolution(r.getResolution())
                        .performanceAspectRatio(r.getAspectRatio());
            }
        }
        List<GenPoolCellVO> cells = new ArrayList<>();
        for (Map.Entry<String, GenPoolCellVO.GenPoolCellVOBuilder> e : builderMap.entrySet()) {
            cells.add(e.getValue()
                    .poolAgents(new ArrayList<>(poolMap.get(e.getKey())))
                    .build());
        }
        return cells;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveCell(GenPoolSaveCellRequest request, String operator) {
        validateCell(request);
        LambdaUpdateWrapper<RightHandGenAgentPool> del = Wrappers.lambdaUpdate();
        del.eq(RightHandGenAgentPool::getStep, request.getStep())
                .eq(RightHandGenAgentPool::getBizCategoryCode, request.getBizCategoryCode())
                .eq(RightHandGenAgentPool::getCreationMode, request.getCreationMode())
                .eq(RightHandGenAgentPool::getScriptType, request.getScriptType())
                .eq(RightHandGenAgentPool::getDelFlag, DEL_FLAG_NORMAL)
                .set(RightHandGenAgentPool::getDelFlag, DEL_FLAG_DELETED)
                .set(RightHandGenAgentPool::getUpdateBy, operator)
                .set(RightHandGenAgentPool::getUpdateTime, DateUtils.getNowDate());
        rightHandGenAgentPoolService.update(del);

        List<RightHandGenAgentPool> toInsert = new ArrayList<>();
        String economyAgent = StrUtil.trimToNull(request.getEconomyAgent());
        String performanceAgent = StrUtil.trimToNull(request.getPerformanceAgent());
        if (StrUtil.isNotBlank(economyAgent)) {
            toInsert.add(buildRow(
                    request,
                    STRATEGY_ECONOMY,
                    economyAgent,
                    StrUtil.trimToNull(request.getEconomyModel()),
                    StrUtil.trimToNull(request.getEconomyResolution()),
                    StrUtil.trimToNull(request.getEconomyAspectRatio()),
                    IS_DEFAULT_YES,
                    1,
                    operator));
        }
        if (StrUtil.isNotBlank(performanceAgent)) {
            toInsert.add(buildRow(
                    request,
                    STRATEGY_PERFORMANCE,
                    performanceAgent,
                    StrUtil.trimToNull(request.getPerformanceModel()),
                    StrUtil.trimToNull(request.getPerformanceResolution()),
                    StrUtil.trimToNull(request.getPerformanceAspectRatio()),
                    IS_DEFAULT_YES,
                    2,
                    operator));
        }
        Set<String> extra = new LinkedHashSet<>();
        if (CollectionUtil.isNotEmpty(request.getExtraPoolAgents())) {
            for (String a : request.getExtraPoolAgents()) {
                String ac = StrUtil.trim(a);
                if (StrUtil.isNotBlank(ac) && !ac.equals(economyAgent) && !ac.equals(performanceAgent)) {
                    extra.add(ac);
                }
            }
        }
        int sort = 10;
        for (String ac : extra) {
            toInsert.add(buildRow(request, STRATEGY_ECONOMY, ac, null, null, null, IS_DEFAULT_NO, sort++, operator));
        }
        if (CollectionUtil.isNotEmpty(toInsert)) {
            rightHandGenAgentPoolService.saveBatch(toInsert);
        }
        log.info(Messages.get(
                "log.application_core.projectgenconfig.matrix.impl.gen_agent_pool_admin_service_impl.2",
                request.getBizCategoryCode(),
                request.getCreationMode(),
                request.getScriptType(),
                toInsert.size()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCell(
            String step, String bizCategoryCode, String creationMode, String scriptType, String operator) {
        LambdaUpdateWrapper<RightHandGenAgentPool> del = Wrappers.lambdaUpdate();
        del.eq(RightHandGenAgentPool::getStep, step)
                .eq(RightHandGenAgentPool::getBizCategoryCode, bizCategoryCode)
                .eq(RightHandGenAgentPool::getCreationMode, creationMode)
                .eq(RightHandGenAgentPool::getScriptType, scriptType)
                .eq(RightHandGenAgentPool::getDelFlag, DEL_FLAG_NORMAL)
                .set(RightHandGenAgentPool::getDelFlag, DEL_FLAG_DELETED)
                .set(RightHandGenAgentPool::getUpdateBy, operator)
                .set(RightHandGenAgentPool::getUpdateTime, DateUtils.getNowDate());
        rightHandGenAgentPoolService.update(del);
    }

    private void validateCell(GenPoolSaveCellRequest request) {
        String economyAgent = StrUtil.trimToNull(request.getEconomyAgent());
        String performanceAgent = StrUtil.trimToNull(request.getPerformanceAgent());
        if (StrUtil.isBlank(economyAgent) && StrUtil.isBlank(performanceAgent)) {
            throw new IllegalArgumentException(Messages.get(
                    "error.application_core.projectgenconfig.matrix.impl.gen_agent_pool_admin_service_impl.1"));
        }
        if (StrUtil.isNotBlank(request.getEconomyModel()) && StrUtil.isBlank(economyAgent)) {
            throw new IllegalArgumentException(Messages.get(
                    "error.application_core.projectgenconfig.matrix.impl.gen_agent_pool_admin_service_impl.2"));
        }
        if (StrUtil.isNotBlank(request.getPerformanceModel()) && StrUtil.isBlank(performanceAgent)) {
            throw new IllegalArgumentException(Messages.get(
                    "error.application_core.projectgenconfig.matrix.impl.gen_agent_pool_admin_service_impl.3"));
        }

        GenPoolOptionsVO options = getOptions(request.getBizCategoryCode());
        Set<String> availableAgents =
                options.getAgents().stream().map(SelectOption::getValue).collect(java.util.stream.Collectors.toSet());
        Map<String, GenPoolModelOptionVO> availableModels = options.getModels().stream()
                .collect(java.util.stream.Collectors.toMap(GenPoolModelOptionVO::getValue, model -> model));

        Set<String> requestedAgents = new LinkedHashSet<>();
        if (StrUtil.isNotBlank(economyAgent)) requestedAgents.add(economyAgent);
        if (StrUtil.isNotBlank(performanceAgent)) requestedAgents.add(performanceAgent);
        if (CollectionUtil.isNotEmpty(request.getExtraPoolAgents())) {
            request.getExtraPoolAgents().stream()
                    .map(StrUtil::trim)
                    .filter(StrUtil::isNotBlank)
                    .forEach(requestedAgents::add);
        }
        for (String agentCode : requestedAgents) {
            if (!availableAgents.contains(agentCode)) {
                throw new IllegalArgumentException(Messages.get(
                        "error.application_core.projectgenconfig.matrix.impl.gen_agent_pool_admin_service_impl.4"));
            }
        }
        validateModelOption(
                "经济模式",
                request.getEconomyModel(),
                request.getEconomyResolution(),
                request.getEconomyAspectRatio(),
                availableModels);
        validateModelOption(
                "性能模式",
                request.getPerformanceModel(),
                request.getPerformanceResolution(),
                request.getPerformanceAspectRatio(),
                availableModels);
    }

    private void validateModelOption(
            String label,
            String modelCode,
            String resolution,
            String aspectRatio,
            Map<String, GenPoolModelOptionVO> availableModels) {
        String code = StrUtil.trimToNull(modelCode);
        if (StrUtil.isBlank(code)) {
            if (StrUtil.isNotBlank(resolution) || StrUtil.isNotBlank(aspectRatio)) {
                throw new IllegalArgumentException(Messages.get(
                        "error.application_core.projectgenconfig.matrix.impl.gen_agent_pool_admin_service_impl.5"));
            }
            return;
        }
        GenPoolModelOptionVO option = availableModels.get(code);
        if (Objects.isNull(option)) {
            throw new IllegalArgumentException(Messages.get(
                    "error.application_core.projectgenconfig.matrix.impl.gen_agent_pool_admin_service_impl.6"));
        }
        if (StrUtil.isNotBlank(resolution)
                && CollectionUtil.isNotEmpty(option.getSizeOptions())
                && !option.getSizeOptions().contains(resolution)) {
            throw new IllegalArgumentException(Messages.get(
                    "error.application_core.projectgenconfig.matrix.impl.gen_agent_pool_admin_service_impl.7"));
        }
        if (StrUtil.isNotBlank(aspectRatio)
                && CollectionUtil.isNotEmpty(option.getAspectRatioOptions())
                && !option.getAspectRatioOptions().contains(aspectRatio)) {
            throw new IllegalArgumentException(Messages.get(
                    "error.application_core.projectgenconfig.matrix.impl.gen_agent_pool_admin_service_impl.8"));
        }
    }

    private RightHandGenAgentPool buildRow(
            GenPoolSaveCellRequest req,
            String strategy,
            String agentCode,
            String modelCode,
            String resolution,
            String aspectRatio,
            String isDefault,
            int sortOrder,
            String operator) {
        RightHandGenAgentPool row = new RightHandGenAgentPool();
        row.setStep(req.getStep());
        row.setBizCategoryCode(req.getBizCategoryCode());
        row.setCreationMode(req.getCreationMode());
        row.setScriptType(req.getScriptType());
        row.setStrategy(strategy);
        row.setAgentCode(agentCode);
        row.setModelCode(modelCode);
        row.setResolution(resolution);
        row.setAspectRatio(aspectRatio);
        row.setIsDefault(isDefault);
        row.setSortOrder(sortOrder);
        row.setStatus(STATUS_ENABLED);
        row.setDelFlag(DEL_FLAG_NORMAL);
        row.setCreateBy(operator);
        row.setCreateTime(DateUtils.getNowDate());
        return row;
    }
}
