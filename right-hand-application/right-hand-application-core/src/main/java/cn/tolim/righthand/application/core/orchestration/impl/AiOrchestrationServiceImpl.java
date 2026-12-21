package cn.tolim.righthand.application.core.orchestration.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.agent.IRightHandAgentService;
import cn.tolim.righthand.application.core.heart.HeartModelRouteService;
import cn.tolim.righthand.application.core.model.definition.ModelCapabilitySelection;
import cn.tolim.righthand.application.core.orchestration.IAiOrchestrationService;
import cn.tolim.righthand.application.core.orchestration.ModelPoolReferenceCodes;
import cn.tolim.righthand.application.core.orchestration.dto.ModelPoolBindingChangeRequest;
import cn.tolim.righthand.application.core.orchestration.dto.ModelPoolBindingQueryRequest;
import cn.tolim.righthand.application.core.orchestration.dto.ModelPoolCapabilitySelection;
import cn.tolim.righthand.application.core.orchestration.dto.RetireResourceRequest;
import cn.tolim.righthand.application.core.orchestration.vo.ModelPoolBindingChangeVO;
import cn.tolim.righthand.application.core.orchestration.vo.ModelPoolBindingModelVO;
import cn.tolim.righthand.application.core.orchestration.vo.ModelPoolBindingPoolVO;
import cn.tolim.righthand.application.core.orchestration.vo.ModelPoolBindingSnapshotVO;
import cn.tolim.righthand.application.core.orchestration.vo.ModelPoolCapabilityVO;
import cn.tolim.righthand.application.core.orchestration.vo.OrchestrationImpactItemVO;
import cn.tolim.righthand.application.core.orchestration.vo.OrchestrationImpactVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAgent;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiBusinessModelBinding;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelFuncConfig;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceLibrary;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenAgentPool;
import cn.tolim.righthand.application.core.platform.domain.RightHandProjectGenConfig;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiBusinessModelBindingMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandProjectGenConfigMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelFuncConfigService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiVoiceLibraryService;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenAgentPoolService;
import cn.tolim.righthand.application.core.platform.service.support.ConfiguredModelReferences;
import cn.tolim.righthand.application.core.platform.service.support.ModelReferenceGuard;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.ApiErrorDetails;
import cn.tolim.righthand.support.result.ApiErrorDetails.DependencyReference;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class AiOrchestrationServiceImpl implements IAiOrchestrationService {
    private static final String NORMAL = "0";
    private static final String DISABLED = "1";
    private static final String MODEL_DELETED = "1";
    private static final String CONFIG_DELETED = "2";
    private static final String ROW_DELETED = "1";
    private static final Integer AGENT_ENABLED = 1;
    private static final Integer AGENT_DISABLED = 0;
    private static final String HISTORY_POLICY = "生成任务、计费记录和历史结果不会删除，继续保留创建时的模型与参数快照。";

    @Autowired
    private IRightHandAiModelService modelService;

    @Autowired
    private ModelReferenceGuard modelReferenceGuard;

    @Autowired
    private IRightHandAiProviderService providerService;

    @Autowired
    private IRightHandAiModelFuncConfigService functionConfigService;

    @Autowired
    private IRightHandAgentService agentService;

    @Autowired
    private IRightHandGenAgentPoolService agentPoolService;

    @Autowired
    private RightHandProjectGenConfigMapper projectGenConfigMapper;

    @Autowired
    private HeartModelRouteService heartModelRoutes;

    @Autowired
    private ModelPoolReferenceCodes referenceCodes;

    @Autowired
    private RightHandAiBusinessModelBindingMapper businessBindingMapper;

    @Autowired
    private IRightHandAiVoiceLibraryService voiceLibraryService;

    @Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelFunctionBindingReconciler capabilityBindings;

    @Override
    public void validateFunctionConfig(RightHandAiModelFuncConfig config) {
        if (Objects.isNull(config)) {
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.1"));
        }
        config.setFuncCode(StrUtil.trim(config.getFuncCode()));
        config.setFuncName(StrUtil.trim(config.getFuncName()));
        config.setModelType(StrUtil.trim(config.getModelType()));
        config.setGenerateMode(StrUtil.trimToNull(config.getGenerateMode()));
        if (StrUtil.isBlank(config.getStatus())) {
            config.setStatus(NORMAL);
        }
        if (StrUtil.isBlank(config.getFuncCode())
                || StrUtil.isBlank(config.getFuncName())
                || StrUtil.isBlank(config.getModelType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.2"));
        }
        if (!Objects.equals(NORMAL, config.getStatus()) && !Objects.equals(DISABLED, config.getStatus())) {
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.3"));
        }

        RightHandAiModelFuncConfig persisted = null;
        if (Objects.nonNull(config.getId())) {
            persisted = functionConfigService.getOne(
                    Wrappers.<RightHandAiModelFuncConfig>lambdaQuery()
                            .select(
                                    RightHandAiModelFuncConfig::getId,
                                    RightHandAiModelFuncConfig::getFuncCode,
                                    RightHandAiModelFuncConfig::getModelIds)
                            .eq(RightHandAiModelFuncConfig::getId, config.getId())
                            .eq(RightHandAiModelFuncConfig::getDelFlag, NORMAL),
                    false);
            if (Objects.isNull(persisted)) {
                throw new ServiceException(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.4"));
            }
            if (!Objects.equals(persisted.getFuncCode(), config.getFuncCode())) {
                throw new ServiceException(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.5"));
            }
        }

        RightHandAiModelFuncConfig duplicate = functionConfigService.getOne(
                Wrappers.<RightHandAiModelFuncConfig>lambdaQuery()
                        .select(RightHandAiModelFuncConfig::getId)
                        .eq(RightHandAiModelFuncConfig::getFuncCode, config.getFuncCode())
                        .eq(RightHandAiModelFuncConfig::getDelFlag, NORMAL)
                        .ne(Objects.nonNull(config.getId()), RightHandAiModelFuncConfig::getId, config.getId()),
                false);
        if (Objects.nonNull(duplicate)) {
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.6"));
        }

        List<Long> modelIds = parseModelIdsStrict(config.getModelIds());
        if (Objects.equals(NORMAL, config.getStatus()) && CollectionUtil.isEmpty(modelIds)) {
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.7"));
        }
        if (CollectionUtil.isNotEmpty(modelIds)) {
            List<RightHandAiModel> models = modelService.list(Wrappers.<RightHandAiModel>lambdaQuery()
                    .select(RightHandAiModel::getId, RightHandAiModel::getModelCode, RightHandAiModel::getModelType)
                    .in(RightHandAiModel::getId, modelIds)
                    .eq(RightHandAiModel::getDelFlag, NORMAL));
            if (models.size() != modelIds.size()) {
                throw new ServiceException(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.8"));
            }
            for (RightHandAiModel model : models) {
                if (!Objects.equals(config.getModelType(), model.getModelType())) {
                    throw new ServiceException(
                            Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.9"));
                }
            }
        }
        config.setModelIds(JSONUtil.toJsonStr(modelIds));

        if (Objects.nonNull(persisted)) {
            validateRemovedModelsNotInUse(
                    config, parseModelIdsSafe(persisted.getModelIds()), new LinkedHashSet<>(modelIds));
        }
    }

    @Override
    public void validateFunctionConfigsRemovable(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return;
        }
        for (Long id : ids) {
            RightHandAiModelFuncConfig config = requireFunctionConfig(id);
            long agentCount = agentService.count(Wrappers.<RightHandAgent>lambdaQuery()
                    .eq(RightHandAgent::getBizCategoryCode, config.getFuncCode())
                    .eq(RightHandAgent::getDelFlag, NORMAL));
            long matrixCount = agentPoolService.count(Wrappers.<RightHandGenAgentPool>lambdaQuery()
                    .eq(RightHandGenAgentPool::getBizCategoryCode, config.getFuncCode())
                    .eq(RightHandGenAgentPool::getDelFlag, NORMAL));
            long projectCount = projectGenConfigMapper.selectCount(Wrappers.<RightHandProjectGenConfig>lambdaQuery()
                    .eq(RightHandProjectGenConfig::getSceneCode, config.getFuncCode())
                    .eq(RightHandProjectGenConfig::getDelFlag, NORMAL));
            if (agentCount + matrixCount + projectCount > 0) {
                throw new ServiceException(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.10"));
            }
        }
    }

    @Override
    public ModelPoolBindingSnapshotVO getModelPoolBindings(ModelPoolBindingQueryRequest request) {
        List<Long> requestedIds = normalizeIds(Objects.isNull(request) ? null : request.getModelIds());
        boolean summary = request != null && request.isSummary() && !requestedIds.isEmpty();
        List<RightHandAiModel> models = modelService.list(Wrappers.<RightHandAiModel>lambdaQuery()
                .select(
                        RightHandAiModel::getId,
                        RightHandAiModel::getModelCode,
                        RightHandAiModel::getModelName,
                        RightHandAiModel::getModelType,
                        RightHandAiModel::getGenerateMode,
                        RightHandAiModel::getStatus)
                .eq(RightHandAiModel::getDelFlag, NORMAL)
                .in(!requestedIds.isEmpty(), RightHandAiModel::getId, requestedIds)
                .orderByDesc(RightHandAiModel::getPriority)
                .orderByAsc(RightHandAiModel::getId));
        Set<Long> existingModelIds =
                models.stream().map(RightHandAiModel::getId).collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, List<ModelPoolCapabilityVO>> modelCapabilities = loadPoolCapabilities(existingModelIds);
        Map<Long, List<Long>> memberships = new LinkedHashMap<>();
        for (Long modelId : existingModelIds) {
            memberships.put(modelId, new ArrayList<>());
        }

        List<RightHandAiModelFuncConfig> pools =
                functionConfigService.list(Wrappers.<RightHandAiModelFuncConfig>lambdaQuery()
                        .select(
                                RightHandAiModelFuncConfig::getId,
                                RightHandAiModelFuncConfig::getFuncName,
                                RightHandAiModelFuncConfig::getFuncCode,
                                RightHandAiModelFuncConfig::getModelType,
                                RightHandAiModelFuncConfig::getGenerateMode,
                                RightHandAiModelFuncConfig::getStatus,
                                RightHandAiModelFuncConfig::getModelIds)
                        .eq(RightHandAiModelFuncConfig::getDelFlag, NORMAL)
                        .orderByDesc(RightHandAiModelFuncConfig::getId));
        Map<Long, List<Long>> configuredByPool = new LinkedHashMap<>();
        Set<Long> referencedIds = new LinkedHashSet<>();
        for (RightHandAiModelFuncConfig pool : pools) {
            try {
                List<Long> ids = parseModelIdsStrict(pool.getModelIds());
                configuredByPool.put(pool.getId(), ids);
                referencedIds.addAll(ids);
            } catch (ServiceException e) {
                log.warn(Messages.get(
                        "log.application_core.orchestration.impl.ai_orchestration_service_impl.1", pool.getId()));
            }
        }
        Map<Long, RightHandAiModel> allModelMap =
                models.stream().collect(Collectors.toMap(RightHandAiModel::getId, model -> model));
        if (!requestedIds.isEmpty()) {
            referencedIds.removeAll(existingModelIds);
            List<Long> remainingIds = new ArrayList<>(referencedIds);
            for (List<Long> batch : cn.hutool.core.collection.ListUtil.partition(remainingIds, 500)) {
                modelService
                        .list(Wrappers.<RightHandAiModel>lambdaQuery()
                                .select(RightHandAiModel::getId, RightHandAiModel::getModelType)
                                .eq(RightHandAiModel::getDelFlag, NORMAL)
                                .in(RightHandAiModel::getId, batch))
                        .forEach(model -> allModelMap.put(model.getId(), model));
            }
        }
        List<ModelPoolBindingPoolVO> poolViews = new ArrayList<>();
        for (RightHandAiModelFuncConfig pool : pools) {
            List<Long> poolModelIds;
            List<Long> configuredIds = configuredByPool.get(pool.getId());
            boolean valid = configuredIds != null;
            int staleModelCount = 0;
            if (valid) {
                poolModelIds = configuredIds.stream()
                        .filter(modelId -> {
                            RightHandAiModel model = allModelMap.get(modelId);
                            return Objects.nonNull(model) && Objects.equals(pool.getModelType(), model.getModelType());
                        })
                        .collect(Collectors.toList());
                staleModelCount = configuredIds.size() - poolModelIds.size();
                valid = configuredIds.stream()
                        .filter(allModelMap::containsKey)
                        .allMatch(modelId -> Objects.equals(
                                pool.getModelType(), allModelMap.get(modelId).getModelType()));
                if (staleModelCount > 0) {
                    log.warn(Messages.get(
                            "log.application_core.orchestration.impl.ai_orchestration_service_impl.2",
                            pool.getId(),
                            staleModelCount));
                }
            } else {
                poolModelIds = Collections.emptyList();
            }
            for (Long modelId : poolModelIds) {
                List<Long> poolIds = memberships.get(modelId);
                if (Objects.nonNull(poolIds)) {
                    poolIds.add(pool.getId());
                }
            }
            poolViews.add(ModelPoolBindingPoolVO.builder()
                    .id(pool.getId())
                    .funcName(pool.getFuncName())
                    .funcCode(pool.getFuncCode())
                    .modelType(pool.getModelType())
                    .generateMode(pool.getGenerateMode())
                    .status(pool.getStatus())
                    .configurationValid(valid)
                    .staleModelCount(staleModelCount)
                    .modelCount(poolModelIds.size())
                    .modelIds(
                            summary
                                    ? poolModelIds.stream()
                                            .filter(existingModelIds::contains)
                                            .toList()
                                    : poolModelIds)
                    .build());
        }
        List<ModelPoolBindingModelVO> modelViews = models.stream()
                .map(model -> ModelPoolBindingModelVO.builder()
                        .id(model.getId())
                        .modelCode(model.getModelCode())
                        .modelName(model.getModelName())
                        .modelType(model.getModelType())
                        .generateMode(model.getGenerateMode())
                        .status(model.getStatus())
                        .poolIds(memberships.getOrDefault(model.getId(), Collections.emptyList()))
                        .capabilities(modelCapabilities.getOrDefault(model.getId(), Collections.emptyList()))
                        .build())
                .collect(Collectors.toList());
        return ModelPoolBindingSnapshotVO.builder()
                .pools(poolViews)
                .models(modelViews)
                .build();
    }

    private Map<Long, List<ModelPoolCapabilityVO>> loadPoolCapabilities(Set<Long> modelIds) {
        if (CollectionUtil.isEmpty(modelIds)) {
            return Collections.emptyMap();
        }
        Map<Long, List<ModelPoolCapabilityVO>> result = new LinkedHashMap<>();
        for (RightHandAiModel model : modelsByIds(modelIds)) {
            for (ModelCapabilityDefinition definition : definitions(model)) {
                result.computeIfAbsent(model.getId(), ignored -> new ArrayList<>())
                        .add(ModelPoolCapabilityVO.builder()
                                .code(definition.getCode())
                                .label(definition.getLabel())
                                .generateMode(definition.getGenerateMode())
                                .enabled(Boolean.TRUE.equals(definition.getEnabled()))
                                .defaultCapability(Boolean.TRUE.equals(definition.getDefaultCapability()))
                                .build());
            }
        }
        return result;
    }

    private List<RightHandAiModel> modelsByIds(Set<Long> modelIds) {
        if (modelIds == null || modelIds.isEmpty()) return List.of();
        return modelService.list(Wrappers.<RightHandAiModel>lambdaQuery()
                .select(RightHandAiModel::getId, RightHandAiModel::getHeartRouteKey)
                .in(RightHandAiModel::getId, modelIds));
    }

    private List<ModelCapabilityDefinition> definitions(Long modelId) {
        RightHandAiModel model = modelService.getById(modelId);
        return model == null ? List.of() : definitions(model);
    }

    private List<ModelCapabilityDefinition> definitions(RightHandAiModel model) {
        if (model == null || StrUtil.isBlank(model.getHeartRouteKey())) return List.of();
        return heartModelRoutes.definitions(model.getHeartRouteKey());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ModelPoolBindingChangeVO bindModelsToPools(ModelPoolBindingChangeRequest request, String operator) {
        return changeModelPoolBindings(request, operator, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ModelPoolBindingChangeVO unbindModelsFromPools(ModelPoolBindingChangeRequest request, String operator) {
        return changeModelPoolBindings(request, operator, false);
    }

    private ModelPoolBindingChangeVO changeModelPoolBindings(
            ModelPoolBindingChangeRequest request, String operator, boolean bind) {
        List<Long> modelIds = normalizeIds(Objects.isNull(request) ? null : request.getModelIds());
        List<Long> poolIds = normalizeIds(Objects.isNull(request) ? null : request.getPoolIds());
        if (CollectionUtil.isEmpty(modelIds)) {
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.11"));
        }
        if (CollectionUtil.isEmpty(poolIds)) {
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.12"));
        }
        List<RightHandAiModel> models = modelService.list(Wrappers.<RightHandAiModel>lambdaQuery()
                .select(
                        RightHandAiModel::getId,
                        RightHandAiModel::getModelCode,
                        RightHandAiModel::getModelName,
                        RightHandAiModel::getModelType,
                        RightHandAiModel::getGenerateMode,
                        RightHandAiModel::getStatus)
                .in(RightHandAiModel::getId, modelIds)
                .eq(RightHandAiModel::getDelFlag, NORMAL));
        if (models.size() != modelIds.size()) {
            log.error(
                    Messages.get("log.application_core.orchestration.impl.ai_orchestration_service_impl.3", modelIds));
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.13"));
        }
        List<RightHandAiModelFuncConfig> pools =
                functionConfigService.list(Wrappers.<RightHandAiModelFuncConfig>lambdaQuery()
                        .in(RightHandAiModelFuncConfig::getId, poolIds)
                        .eq(RightHandAiModelFuncConfig::getDelFlag, NORMAL)
                        .orderByAsc(RightHandAiModelFuncConfig::getId)
                        .last("for update"));
        if (pools.size() != poolIds.size()) {
            log.error(Messages.get("log.application_core.orchestration.impl.ai_orchestration_service_impl.4", poolIds));
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.14"));
        }

        Map<Long, Map<Long, ModelPoolCapabilitySelection>> requestedSelections =
                bind ? normalizeCapabilitySelections(request, modelIds, poolIds) : Collections.emptyMap();
        Map<Long, List<Long>> configuredIdsByPool = new LinkedHashMap<>();
        Set<Long> referencedModelIds = new LinkedHashSet<>(modelIds);
        for (RightHandAiModelFuncConfig pool : pools) {
            try {
                List<Long> configuredIds = parseModelIdsStrict(pool.getModelIds());
                configuredIdsByPool.put(pool.getId(), configuredIds);
                referencedModelIds.addAll(configuredIds);
            } catch (ServiceException e) {
                log.error(Messages.get(
                        "log.application_core.orchestration.impl.ai_orchestration_service_impl.5", pool.getId()));
                throw new ServiceException(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.15"));
            }
        }
        Map<Long, RightHandAiModel> activeModels = CollectionUtil.isEmpty(referencedModelIds)
                ? Collections.emptyMap()
                : modelService
                        .list(Wrappers.<RightHandAiModel>lambdaQuery()
                                .select(
                                        RightHandAiModel::getId,
                                        RightHandAiModel::getModelCode,
                                        RightHandAiModel::getModelName,
                                        RightHandAiModel::getModelType,
                                        RightHandAiModel::getStatus)
                                .in(RightHandAiModel::getId, referencedModelIds)
                                .eq(RightHandAiModel::getDelFlag, NORMAL))
                        .stream()
                        .collect(Collectors.toMap(RightHandAiModel::getId, model -> model));

        int changedPoolCount = 0;
        int changedRelationCount = 0;
        int unchangedRelationCount = 0;
        for (RightHandAiModelFuncConfig pool : pools) {
            if (bind) {
                for (RightHandAiModel model : models) {
                    if (!Objects.equals(pool.getModelType(), model.getModelType())) {
                        log.error(Messages.get(
                                "log.application_core.orchestration.impl.ai_orchestration_service_impl.6",
                                model.getId(),
                                pool.getId()));
                        throw new ServiceException(Messages.get(
                                "error.application_core.orchestration.impl.ai_orchestration_service_impl.16"));
                    }
                }
            }
            List<Long> configuredIds = configuredIdsByPool.getOrDefault(pool.getId(), Collections.emptyList());
            LinkedHashSet<Long> currentIds = new LinkedHashSet<>();
            int staleModelCount = 0;
            for (Long currentId : configuredIds) {
                RightHandAiModel currentModel = activeModels.get(currentId);
                if (currentModel == null) {
                    staleModelCount++;
                    continue;
                }
                if (!Objects.equals(pool.getModelType(), currentModel.getModelType())) {
                    throw new ServiceException(
                            Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.16"));
                }
                currentIds.add(currentId);
            }
            if (staleModelCount > 0) {
                log.warn(Messages.get(
                        "log.application_core.orchestration.impl.ai_orchestration_service_impl.7",
                        pool.getId(),
                        staleModelCount));
            }
            LinkedHashSet<Long> nextIds = new LinkedHashSet<>(currentIds);
            int changedForPool = 0;
            for (Long modelId : modelIds) {
                boolean changed = bind ? nextIds.add(modelId) : nextIds.remove(modelId);
                if (changed) {
                    changedForPool++;
                } else {
                    unchangedRelationCount++;
                }
            }
            if (!bind) {
                capabilityBindings.removeForModels(pool.getFuncCode(), modelIds);
            }
            if (changedForPool == 0 && staleModelCount == 0) {
                continue;
            }
            RightHandAiModelFuncConfig next = new RightHandAiModelFuncConfig();
            next.setId(pool.getId());
            next.setFuncName(pool.getFuncName());
            next.setFuncCode(pool.getFuncCode());
            next.setModelType(pool.getModelType());
            next.setGenerateMode(pool.getGenerateMode());
            next.setStatus(pool.getStatus());
            next.setModelIds(JSONUtil.toJsonStr(new ArrayList<>(nextIds)));
            if (!bind && request.getPoolReplacementCodes() != null)
                next.setRemovedModelReplacementCode(
                        request.getPoolReplacementCodes().get(pool.getId()));
            prepareFunctionUpdate(next, operator);
            Map<Long, ModelPoolCapabilitySelection> selectionsForPool =
                    requestedSelections.getOrDefault(pool.getId(), Collections.emptyMap()).entrySet().stream()
                            .filter(entry -> !currentIds.contains(entry.getKey()))
                            .collect(Collectors.toMap(
                                    Map.Entry::getKey, Map.Entry::getValue, (left, right) -> left, LinkedHashMap::new));
            if (bind) {
                for (Long newlyBoundId : nextIds) {
                    if (currentIds.contains(newlyBoundId)) continue;
                    boolean structured = !definitions(newlyBoundId).isEmpty();
                    if (structured && !selectionsForPool.containsKey(newlyBoundId)) {
                        throw new ServiceException(Messages.get(
                                "error.application_core.orchestration.impl.ai_orchestration_service_impl.17"));
                    }
                }
            }
            capabilityBindings.reconcile(next, operator, selectionsForPool);
            RightHandAiModelFuncConfig update = new RightHandAiModelFuncConfig();
            update.setId(pool.getId());
            update.setModelIds(next.getModelIds());
            update.setUpdateBy(operator);
            update.setUpdateTime(DateUtils.getNowDate());
            if (!functionConfigService.updateById(update)) {
                log.error(Messages.get(
                        "log.application_core.orchestration.impl.ai_orchestration_service_impl.8", pool.getId()));
                throw new ServiceException(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.18"));
            }
            changedPoolCount++;
            changedRelationCount += changedForPool;
        }
        log.info(Messages.get(
                "log.application_core.orchestration.impl.ai_orchestration_service_impl.9",
                bind
                        ? Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.46")
                        : Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.47"),
                modelIds.size(),
                poolIds.size(),
                changedPoolCount,
                changedRelationCount,
                operator));
        return ModelPoolBindingChangeVO.builder()
                .requestedModelCount(modelIds.size())
                .requestedPoolCount(poolIds.size())
                .changedPoolCount(changedPoolCount)
                .changedRelationCount(changedRelationCount)
                .unchangedRelationCount(unchangedRelationCount)
                .snapshot(getModelPoolBindings(null))
                .build();
    }

    private List<Long> normalizeIds(List<Long> ids) {
        if (CollectionUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return new ArrayList<>(ids.stream()
                .filter(Objects::nonNull)
                .filter(id -> id > 0)
                .collect(Collectors.toCollection(LinkedHashSet::new)));
    }

    private Map<Long, Map<Long, ModelPoolCapabilitySelection>> normalizeCapabilitySelections(
            ModelPoolBindingChangeRequest request, List<Long> modelIds, List<Long> poolIds) {
        if (request == null || CollectionUtil.isEmpty(request.getCapabilitySelections())) {
            return Collections.emptyMap();
        }
        Set<Long> allowedModels = new LinkedHashSet<>(modelIds);
        Set<Long> allowedPools = new LinkedHashSet<>(poolIds);
        Map<Long, Map<Long, ModelPoolCapabilitySelection>> result = new LinkedHashMap<>();
        for (ModelPoolCapabilitySelection selection : request.getCapabilitySelections()) {
            if (selection == null
                    || !allowedModels.contains(selection.getModelId())
                    || !allowedPools.contains(selection.getPoolId())) {
                throw new ServiceException(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.19"));
            }
            ModelPoolCapabilitySelection previous = result.computeIfAbsent(
                            selection.getPoolId(), ignored -> new LinkedHashMap<>())
                    .putIfAbsent(selection.getModelId(), selection);
            if (previous != null) {
                throw new ServiceException(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.20"));
            }
        }
        return result;
    }

    private String modelLabel(RightHandAiModel model) {
        if (StrUtil.isNotBlank(model.getModelName())) return model.getModelName();
        if (StrUtil.isNotBlank(model.getModelCode())) return model.getModelCode();
        return "#" + model.getId();
    }

    private String poolLabel(RightHandAiModelFuncConfig pool) {
        if (StrUtil.isNotBlank(pool.getFuncName())) return pool.getFuncName();
        if (StrUtil.isNotBlank(pool.getFuncCode())) return pool.getFuncCode();
        return "#" + pool.getId();
    }

    @Override
    public OrchestrationImpactVO previewModelRetirement(Long modelId) {
        RightHandAiModel model = requireModel(modelId, false);
        List<RightHandAiModelFuncConfig> pools = findModelPools(modelId);
        long agentCount = countAgentsByModel(model.getModelCode());
        long matrixCount = countMatrixByModel(model.getModelCode());
        long projectCount = countProjectsByModel(model.getModelCode());
        long voiceCount = countVoicesByModel(modelId);
        List<OrchestrationImpactItemVO> refs = new ArrayList<>();
        refs.add(item("model_pool", "模型池", pools.size(), "替换模型ID，或从非空模型池移除"));
        refs.add(item("agent", "智能体默认模型", agentCount, "替换默认模型，或清空后由业务兜底"));
        refs.add(item("matrix", "策略矩阵", matrixCount, "替换矩阵模型，或清空后由智能体兜底"));
        refs.add(item("project_config", "项目级个性化配置", projectCount, "替换模型，或停用该条个性化配置"));
        refs.add(item("voice", "关联音色", voiceCount, "随模型停用，保留音色归属和历史数据"));
        long total = pools.size() + agentCount + matrixCount + projectCount + voiceCount;
        return OrchestrationImpactVO.builder()
                .resourceType("model")
                .resourceId(model.getId())
                .resourceCode(model.getModelCode())
                .resourceName(model.getModelName())
                .activeReferenceCount(total)
                .canRetireDirectly(total == 0)
                .replacementSupported(true)
                .references(refs)
                .historyPolicy(HISTORY_POLICY)
                .build();
    }

    @Override
    public OrchestrationImpactVO previewAgentRetirement(Long agentId) {
        RightHandAgent agent = requireAgent(agentId, false);
        long matrixCount = countMatrixByAgent(agent.getAgentCode());
        long projectCount = countProjectsByAgent(agent.getAgentCode());
        List<OrchestrationImpactItemVO> refs = new ArrayList<>();
        refs.add(item("matrix", "策略矩阵", matrixCount, "替换智能体，或移除相关候选/默认项"));
        refs.add(item("project_config", "项目级个性化配置", projectCount, "替换智能体，或停用该条个性化配置"));
        long total = matrixCount + projectCount;
        return OrchestrationImpactVO.builder()
                .resourceType("agent")
                .resourceId(agent.getId())
                .resourceCode(agent.getAgentCode())
                .resourceName(agent.getName())
                .bizCategoryCode(agent.getBizCategoryCode())
                .activeReferenceCount(total)
                .canRetireDirectly(total == 0)
                .replacementSupported(true)
                .references(refs)
                .historyPolicy(HISTORY_POLICY)
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int deleteModelsIfUnreferenced(Long[] modelIds, String operator) {
        if (modelIds == null || modelIds.length == 0) {
            return 0;
        }
        modelReferenceGuard.assertDeletable(java.util.Arrays.asList(modelIds));
        for (Long modelId : modelIds) {
            OrchestrationImpactVO impact = previewModelRetirement(modelId);
            if (!impact.isCanRetireDirectly()) {
                throw new ServiceException(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.21"));
            }
        }
        int affected = 0;
        for (Long modelId : modelIds) {
            affected += softDeleteModel(modelId, operator);
        }
        return affected;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int deleteAgentIfUnreferenced(Long agentId, String operator) {
        assertLegacyAgentUnreferenced(agentId);
        OrchestrationImpactVO impact = previewAgentRetirement(agentId);
        if (!impact.isCanRetireDirectly()) {
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.22"));
        }
        return softDeleteAgent(agentId, operator);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void retireModel(Long modelId, RetireResourceRequest request, String operator) {
        requireConfirmed(request);
        modelReferenceGuard.assertDeletable(java.util.Collections.singletonList(modelId));
        RightHandAiModel target = requireModel(modelId, true);
        String replacementCode = StrUtil.trimToNull(request.getReplacementCode());
        RightHandAiModel replacement = null;
        if (StrUtil.isNotBlank(replacementCode)) {
            replacement = requireReplacementModel(target, replacementCode);
        }

        List<RightHandAiModelFuncConfig> pools = findModelPools(modelId);
        for (RightHandAiModelFuncConfig pool : pools) {
            List<Long> currentIds = parseModelIdsStrict(pool.getModelIds());
            List<Long> nextIds =
                    replaceModelId(currentIds, modelId, Objects.isNull(replacement) ? null : replacement.getId());
            if (CollectionUtil.isEmpty(nextIds)) {
                throw new ServiceException(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.23"));
            }
            if (Objects.nonNull(replacement) && !Objects.equals(pool.getModelType(), replacement.getModelType())) {
                throw new ServiceException(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.24"));
            }
            pool.setModelIds(JSONUtil.toJsonStr(nextIds));
            capabilityBindings.reconcile(pool, operator);
            RightHandAiModelFuncConfig update = new RightHandAiModelFuncConfig();
            update.setId(pool.getId());
            update.setModelIds(pool.getModelIds());
            update.setUpdateBy(operator);
            update.setUpdateTime(DateUtils.getNowDate());
            functionConfigService.updateById(update);
        }

        String nextModelCode = Objects.isNull(replacement) ? null : replacement.getModelCode();
        updateAgentModelReferences(target.getModelCode(), nextModelCode, operator);
        updateMatrixModelReferences(target.getModelCode(), nextModelCode, operator);
        updateProjectModelReferences(target.getModelCode(), nextModelCode, operator);
        disableModelVoices(target.getId(), operator);
        softDeleteModel(target.getId(), operator);
        log.info(Messages.get(
                "log.application_core.orchestration.impl.ai_orchestration_service_impl.10",
                target.getId(),
                target.getModelCode(),
                nextModelCode,
                operator));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void retireAgent(Long agentId, RetireResourceRequest request, String operator) {
        requireConfirmed(request);
        assertLegacyAgentUnreferenced(agentId);
        RightHandAgent target = requireAgent(agentId, true);
        String replacementCode = StrUtil.trimToNull(request.getReplacementCode());
        RightHandAgent replacement = null;
        if (StrUtil.isNotBlank(replacementCode)) {
            replacement = agentService
                    .list(Wrappers.<RightHandAgent>lambdaQuery()
                            .select(
                                    RightHandAgent::getId,
                                    RightHandAgent::getAgentCode,
                                    RightHandAgent::getBizCategoryCode,
                                    RightHandAgent::getStatus,
                                    RightHandAgent::getDelFlag)
                            .eq(RightHandAgent::getAgentCode, replacementCode)
                            .eq(RightHandAgent::getDelFlag, NORMAL)
                            .last("limit 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (Objects.isNull(replacement) || !Objects.equals(AGENT_ENABLED, replacement.getStatus())) {
                throw new ServiceException(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.25"));
            }
            if (Objects.equals(target.getAgentCode(), replacement.getAgentCode())) {
                throw new ServiceException(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.26"));
            }
            if (!Objects.equals(target.getBizCategoryCode(), replacement.getBizCategoryCode())) {
                throw new ServiceException(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.27"));
            }
        }

        String nextAgentCode = Objects.isNull(replacement) ? null : replacement.getAgentCode();
        updateMatrixAgentReferences(target.getAgentCode(), nextAgentCode, operator);
        updateProjectAgentReferences(target.getAgentCode(), nextAgentCode, operator);
        softDeleteAgent(target.getId(), operator);
        log.info(Messages.get(
                "log.application_core.orchestration.impl.ai_orchestration_service_impl.11",
                target.getId(),
                target.getAgentCode(),
                nextAgentCode,
                operator));
    }

    private void validateRemovedModelsNotInUse(
            RightHandAiModelFuncConfig config, Set<Long> beforeIds, Set<Long> nextIds) {
        String funcCode = config.getFuncCode();
        Set<Long> removed = new LinkedHashSet<>(beforeIds);
        removed.removeAll(nextIds);
        if (CollectionUtil.isEmpty(removed)) {
            return;
        }
        List<String> removedCodes = referenceCodes.resolve(removed);
        if (CollectionUtil.isEmpty(removedCodes)) {
            return;
        }
        long agentCount = agentService.count(Wrappers.<RightHandAgent>lambdaQuery()
                .eq(RightHandAgent::getBizCategoryCode, funcCode)
                .in(RightHandAgent::getModelCode, removedCodes)
                .eq(RightHandAgent::getDelFlag, NORMAL));
        long matrixCount = agentPoolService.count(Wrappers.<RightHandGenAgentPool>lambdaQuery()
                .eq(RightHandGenAgentPool::getBizCategoryCode, funcCode)
                .in(RightHandGenAgentPool::getModelCode, removedCodes)
                .eq(RightHandGenAgentPool::getDelFlag, NORMAL));
        long projectCount = projectGenConfigMapper.selectCount(Wrappers.<RightHandProjectGenConfig>lambdaQuery()
                .eq(RightHandProjectGenConfig::getSceneCode, funcCode)
                .in(RightHandProjectGenConfig::getModelCode, removedCodes)
                .eq(RightHandProjectGenConfig::getDelFlag, NORMAL));
        if (agentCount + matrixCount + projectCount > 0) {
            if (!"text".equals(config.getModelType()) || StrUtil.isBlank(config.getRemovedModelReplacementCode())) {
                log.info(Messages.get(
                        "log.application_core.orchestration.impl.ai_orchestration_service_impl.12",
                        funcCode,
                        agentCount,
                        matrixCount,
                        projectCount));
                throw new ServiceException(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.28"));
            }
            requirePoolReplacement(config, nextIds);
        }
    }

    private RightHandAiModel requirePoolReplacement(RightHandAiModelFuncConfig config, Set<Long> nextIds) {
        if (!"text".equals(config.getModelType()) || nextIds.isEmpty())
            throw replacementError(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.39"));
        RightHandAiModel replacement = modelService.getOne(Wrappers.<RightHandAiModel>lambdaQuery()
                .in(RightHandAiModel::getId, nextIds)
                .eq(RightHandAiModel::getModelCode, config.getRemovedModelReplacementCode())
                .eq(RightHandAiModel::getModelType, "text")
                .eq(RightHandAiModel::getStatus, NORMAL)
                .eq(RightHandAiModel::getDelFlag, NORMAL));
        if (replacement == null
                || providerService.count(Wrappers.<RightHandAiProvider>lambdaQuery()
                                .eq(RightHandAiProvider::getId, replacement.getProviderId())
                                .eq(RightHandAiProvider::getStatus, NORMAL)
                                .eq(RightHandAiProvider::getDelFlag, NORMAL))
                        != 1)
            throw replacementError(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.40"));
        RightHandAiModelFuncConfig previous = functionConfigService.getById(config.getId());
        if (previous == null || !parseModelIdsSafe(previous.getModelIds()).contains(replacement.getId()))
            throw replacementError(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.41"));
        List<ModelCapabilityDefinition> definitions = definitions(replacement);
        if (!definitions.isEmpty()) {
            var selections = (config.getModelBindings() == null
                            ? businessBindingMapper.selectList(Wrappers.<RightHandAiBusinessModelBinding>lambdaQuery()
                                    .eq(RightHandAiBusinessModelBinding::getFuncCode, config.getFuncCode()))
                            : config.getModelBindings())
                    .stream()
                            .filter(row -> Objects.equals(row.getModelId(), replacement.getId())
                                    && Boolean.TRUE.equals(row.getDefaultCapability()))
                            .toList();
            if (selections.size() != 1)
                throw replacementError(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.42"));
            var selected = ModelCapabilitySelection.candidates(
                    definitions, selections.get(0).getCapabilityCode());
            if (selected.size() != 1)
                throw replacementError(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.43"));
            long routes = selected.get(0).getBindings() == null
                    ? 0
                    : selected.get(0).getBindings().stream()
                            .filter(route -> Boolean.TRUE.equals(route.getEnabled())
                                    && Boolean.TRUE.equals(route.getDefaultBinding()))
                            .count();
            if (routes != 1)
                throw replacementError(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.44"));
        }
        return replacement;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void prepareFunctionUpdate(RightHandAiModelFuncConfig config, String operator) {
        validateFunctionConfig(config);
        if (config.getId() == null || StrUtil.isBlank(config.getRemovedModelReplacementCode())) return;
        RightHandAiModelFuncConfig before = functionConfigService.getById(config.getId());
        if (before == null) return;
        Set<Long> retained = parseModelIdsSafe(config.getModelIds());
        Set<Long> removed = new LinkedHashSet<>(parseModelIdsSafe(before.getModelIds()));
        removed.removeAll(retained);
        if (removed.isEmpty()) return;
        RightHandAiModel replacement = requirePoolReplacement(config, retained);
        List<String> codes = referenceCodes.resolve(removed);
        if (codes.isEmpty()) return;
        String nextCode = replacement.getModelCode();
        String biz = config.getFuncCode();
        boolean agentsChanged = agentService.update(Wrappers.<RightHandAgent>lambdaUpdate()
                .eq(RightHandAgent::getBizCategoryCode, biz)
                .in(RightHandAgent::getModelCode, codes)
                .eq(RightHandAgent::getDelFlag, NORMAL)
                .set(RightHandAgent::getModelCode, nextCode)
                .set(RightHandAgent::getUpdateBy, operator)
                .set(RightHandAgent::getUpdateTime, DateUtils.getNowDate()));
        agentPoolService.update(Wrappers.<RightHandGenAgentPool>lambdaUpdate()
                .eq(RightHandGenAgentPool::getBizCategoryCode, biz)
                .in(RightHandGenAgentPool::getModelCode, codes)
                .eq(RightHandGenAgentPool::getDelFlag, NORMAL)
                .set(RightHandGenAgentPool::getModelCode, nextCode)
                .set(RightHandGenAgentPool::getResolution, null)
                .set(RightHandGenAgentPool::getAspectRatio, null)
                .set(RightHandGenAgentPool::getUpdateBy, operator)
                .set(RightHandGenAgentPool::getUpdateTime, DateUtils.getNowDate()));
        projectGenConfigMapper.update(
                null,
                Wrappers.<RightHandProjectGenConfig>lambdaUpdate()
                        .eq(RightHandProjectGenConfig::getSceneCode, biz)
                        .in(RightHandProjectGenConfig::getModelCode, codes)
                        .eq(RightHandProjectGenConfig::getDelFlag, NORMAL)
                        .set(RightHandProjectGenConfig::getModelCode, nextCode)
                        .set(RightHandProjectGenConfig::getResolution, null)
                        .set(RightHandProjectGenConfig::getAspectRatio, null)
                        .set(RightHandProjectGenConfig::getUpdateBy, operator)
                        .set(RightHandProjectGenConfig::getUpdateTime, DateUtils.getNowDate()));
        log.info(Messages.get(
                "log.application_core.orchestration.impl.ai_orchestration_service_impl.13",
                biz,
                removed,
                replacement.getId(),
                agentsChanged,
                operator));
    }

    private ServiceException replacementError(String message) {
        log.info(Messages.get("log.application_core.orchestration.impl.ai_orchestration_service_impl.14", message));
        return new ServiceException(message);
    }

    private RightHandAiModelFuncConfig requireFunctionConfig(Long id) {
        RightHandAiModelFuncConfig config = functionConfigService.getOne(
                Wrappers.<RightHandAiModelFuncConfig>lambdaQuery()
                        .select(
                                RightHandAiModelFuncConfig::getId,
                                RightHandAiModelFuncConfig::getFuncCode,
                                RightHandAiModelFuncConfig::getFuncName)
                        .eq(RightHandAiModelFuncConfig::getId, id)
                        .eq(RightHandAiModelFuncConfig::getDelFlag, NORMAL),
                false);
        if (Objects.isNull(config)) {
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.4"));
        }
        return config;
    }

    private RightHandAiModel requireModel(Long id, boolean forUpdate) {
        if (Objects.isNull(id)) {
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.29"));
        }
        var wrapper = Wrappers.<RightHandAiModel>lambdaQuery()
                .select(
                        RightHandAiModel::getId,
                        RightHandAiModel::getModelCode,
                        RightHandAiModel::getModelName,
                        RightHandAiModel::getProviderId,
                        RightHandAiModel::getModelType,
                        RightHandAiModel::getGenerateMode,
                        RightHandAiModel::getStatus,
                        RightHandAiModel::getDelFlag)
                .eq(RightHandAiModel::getId, id)
                .eq(RightHandAiModel::getDelFlag, NORMAL)
                .last(forUpdate ? "limit 1 for update" : "limit 1");
        // list(wrapper) keeps the explicit limit/lock SQL and avoids the RowBounds LIMIT added by getOne.
        RightHandAiModel model = modelService.list(wrapper).stream().findFirst().orElse(null);
        if (Objects.isNull(model)) {
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.30"));
        }
        return model;
    }

    private RightHandAgent requireAgent(Long id, boolean forUpdate) {
        if (Objects.isNull(id)) {
            throw new ServiceException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.5"));
        }
        var wrapper = Wrappers.<RightHandAgent>lambdaQuery()
                .select(
                        RightHandAgent::getId,
                        RightHandAgent::getAgentCode,
                        RightHandAgent::getName,
                        RightHandAgent::getBizCategoryCode,
                        RightHandAgent::getStatus,
                        RightHandAgent::getDelFlag)
                .eq(RightHandAgent::getId, id)
                .eq(RightHandAgent::getDelFlag, NORMAL)
                .last(forUpdate ? "limit 1 for update" : "limit 1");
        // selectOne/getOne adds its own LIMIT via RowBounds, which conflicts with the explicit limit/lock suffix.
        // list(wrapper) keeps the explicit FOR UPDATE (when requested) and does not append a second LIMIT.
        RightHandAgent agent = agentService.list(wrapper).stream().findFirst().orElse(null);
        if (Objects.isNull(agent)) {
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.31"));
        }
        return agent;
    }

    private RightHandAiModel requireReplacementModel(RightHandAiModel target, String replacementCode) {
        RightHandAiModel replacement = modelService
                .list(Wrappers.<RightHandAiModel>lambdaQuery()
                        .select(
                                RightHandAiModel::getId,
                                RightHandAiModel::getModelCode,
                                RightHandAiModel::getModelName,
                                RightHandAiModel::getProviderId,
                                RightHandAiModel::getModelType,
                                RightHandAiModel::getGenerateMode,
                                RightHandAiModel::getStatus,
                                RightHandAiModel::getDelFlag)
                        .eq(RightHandAiModel::getModelCode, replacementCode)
                        .eq(RightHandAiModel::getDelFlag, NORMAL)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(replacement) || !Objects.equals(NORMAL, replacement.getStatus())) {
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.32"));
        }
        if (Objects.equals(target.getId(), replacement.getId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.33"));
        }
        if (!Objects.equals(target.getModelType(), replacement.getModelType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.34"));
        }
        RightHandAiProvider provider = providerService
                .list(Wrappers.<RightHandAiProvider>lambdaQuery()
                        .select(
                                RightHandAiProvider::getId,
                                RightHandAiProvider::getStatus,
                                RightHandAiProvider::getDelFlag)
                        .eq(RightHandAiProvider::getId, replacement.getProviderId())
                        .eq(RightHandAiProvider::getStatus, NORMAL)
                        .eq(RightHandAiProvider::getDelFlag, NORMAL)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(provider)) {
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.35"));
        }
        return replacement;
    }

    private List<RightHandAiModelFuncConfig> findModelPools(Long modelId) {
        List<RightHandAiModelFuncConfig> all =
                functionConfigService.list(Wrappers.<RightHandAiModelFuncConfig>lambdaQuery()
                        .select(
                                RightHandAiModelFuncConfig::getId,
                                RightHandAiModelFuncConfig::getFuncCode,
                                RightHandAiModelFuncConfig::getFuncName,
                                RightHandAiModelFuncConfig::getModelType,
                                RightHandAiModelFuncConfig::getGenerateMode,
                                RightHandAiModelFuncConfig::getModelIds,
                                RightHandAiModelFuncConfig::getStatus)
                        .eq(RightHandAiModelFuncConfig::getDelFlag, NORMAL));
        if (CollectionUtil.isEmpty(all)) {
            return Collections.emptyList();
        }
        return all.stream()
                .filter(config -> parseModelIdsSafe(config.getModelIds()).contains(modelId))
                .collect(Collectors.toList());
    }

    private long countAgentsByModel(String modelCode) {
        return agentService.count(Wrappers.<RightHandAgent>lambdaQuery()
                .eq(RightHandAgent::getModelCode, modelCode)
                .eq(RightHandAgent::getDelFlag, NORMAL));
    }

    private long countMatrixByModel(String modelCode) {
        return agentPoolService.count(Wrappers.<RightHandGenAgentPool>lambdaQuery()
                .eq(RightHandGenAgentPool::getModelCode, modelCode)
                .eq(RightHandGenAgentPool::getDelFlag, NORMAL));
    }

    private long countProjectsByModel(String modelCode) {
        return projectGenConfigMapper.selectCount(Wrappers.<RightHandProjectGenConfig>lambdaQuery()
                .eq(RightHandProjectGenConfig::getModelCode, modelCode)
                .eq(RightHandProjectGenConfig::getDelFlag, NORMAL));
    }

    private long countVoicesByModel(Long modelId) {
        return voiceLibraryService.count(Wrappers.<RightHandAiVoiceLibrary>lambdaQuery()
                .eq(RightHandAiVoiceLibrary::getModelId, modelId)
                .eq(RightHandAiVoiceLibrary::getStatus, NORMAL)
                .eq(RightHandAiVoiceLibrary::getDelFlag, NORMAL));
    }

    private long countMatrixByAgent(String agentCode) {
        return agentPoolService.count(Wrappers.<RightHandGenAgentPool>lambdaQuery()
                .eq(RightHandGenAgentPool::getAgentCode, agentCode)
                .eq(RightHandGenAgentPool::getDelFlag, NORMAL));
    }

    private long countProjectsByAgent(String agentCode) {
        return projectGenConfigMapper.selectCount(Wrappers.<RightHandProjectGenConfig>lambdaQuery()
                .eq(RightHandProjectGenConfig::getAgentCode, agentCode)
                .eq(RightHandProjectGenConfig::getDelFlag, NORMAL));
    }

    private void updateAgentModelReferences(String oldCode, String nextCode, String operator) {
        LambdaUpdateWrapper<RightHandAgent> update = Wrappers.<RightHandAgent>lambdaUpdate()
                .eq(RightHandAgent::getModelCode, oldCode)
                .eq(RightHandAgent::getDelFlag, NORMAL)
                .set(RightHandAgent::getModelCode, nextCode)
                .set(RightHandAgent::getUpdateBy, operator)
                .set(RightHandAgent::getUpdateTime, DateUtils.getNowDate());
        agentService.update(update);
    }

    private void updateMatrixModelReferences(String oldCode, String nextCode, String operator) {
        LambdaUpdateWrapper<RightHandGenAgentPool> update = Wrappers.<RightHandGenAgentPool>lambdaUpdate()
                .eq(RightHandGenAgentPool::getModelCode, oldCode)
                .eq(RightHandGenAgentPool::getDelFlag, NORMAL)
                .set(RightHandGenAgentPool::getModelCode, nextCode)
                .set(RightHandGenAgentPool::getUpdateBy, operator)
                .set(RightHandGenAgentPool::getUpdateTime, DateUtils.getNowDate());
        agentPoolService.update(update);
    }

    private void updateProjectModelReferences(String oldCode, String nextCode, String operator) {
        LambdaUpdateWrapper<RightHandProjectGenConfig> update = Wrappers.<RightHandProjectGenConfig>lambdaUpdate()
                .eq(RightHandProjectGenConfig::getModelCode, oldCode)
                .eq(RightHandProjectGenConfig::getDelFlag, NORMAL)
                .set(Objects.nonNull(nextCode), RightHandProjectGenConfig::getModelCode, nextCode)
                .set(Objects.isNull(nextCode), RightHandProjectGenConfig::getDelFlag, ROW_DELETED)
                .set(RightHandProjectGenConfig::getUpdateBy, operator)
                .set(RightHandProjectGenConfig::getUpdateTime, DateUtils.getNowDate());
        projectGenConfigMapper.update(null, update);
    }

    private void disableModelVoices(Long modelId, String operator) {
        voiceLibraryService.update(Wrappers.<RightHandAiVoiceLibrary>lambdaUpdate()
                .eq(RightHandAiVoiceLibrary::getModelId, modelId)
                .eq(RightHandAiVoiceLibrary::getStatus, NORMAL)
                .eq(RightHandAiVoiceLibrary::getDelFlag, NORMAL)
                .set(RightHandAiVoiceLibrary::getStatus, DISABLED)
                .set(RightHandAiVoiceLibrary::getOfflineTime, new Date())
                .set(RightHandAiVoiceLibrary::getUpdateBy, operator)
                .set(RightHandAiVoiceLibrary::getUpdateTime, DateUtils.getNowDate()));
    }

    private void updateMatrixAgentReferences(String oldCode, String nextCode, String operator) {
        LambdaUpdateWrapper<RightHandGenAgentPool> update = Wrappers.<RightHandGenAgentPool>lambdaUpdate()
                .eq(RightHandGenAgentPool::getAgentCode, oldCode)
                .eq(RightHandGenAgentPool::getDelFlag, NORMAL)
                .set(Objects.nonNull(nextCode), RightHandGenAgentPool::getAgentCode, nextCode)
                .set(Objects.isNull(nextCode), RightHandGenAgentPool::getDelFlag, ROW_DELETED)
                .set(RightHandGenAgentPool::getUpdateBy, operator)
                .set(RightHandGenAgentPool::getUpdateTime, DateUtils.getNowDate());
        agentPoolService.update(update);
    }

    private void updateProjectAgentReferences(String oldCode, String nextCode, String operator) {
        LambdaUpdateWrapper<RightHandProjectGenConfig> update = Wrappers.<RightHandProjectGenConfig>lambdaUpdate()
                .eq(RightHandProjectGenConfig::getAgentCode, oldCode)
                .eq(RightHandProjectGenConfig::getDelFlag, NORMAL)
                .set(Objects.nonNull(nextCode), RightHandProjectGenConfig::getAgentCode, nextCode)
                .set(Objects.isNull(nextCode), RightHandProjectGenConfig::getDelFlag, ROW_DELETED)
                .set(RightHandProjectGenConfig::getUpdateBy, operator)
                .set(RightHandProjectGenConfig::getUpdateTime, DateUtils.getNowDate());
        projectGenConfigMapper.update(null, update);
    }

    private int softDeleteModel(Long modelId, String operator) {
        modelReferenceGuard.assertDeletable(List.of(modelId));
        return modelService.update(Wrappers.<RightHandAiModel>lambdaUpdate()
                        .eq(RightHandAiModel::getId, modelId)
                        .eq(RightHandAiModel::getDelFlag, NORMAL)
                        .set(RightHandAiModel::getStatus, DISABLED)
                        .set(RightHandAiModel::getDelFlag, MODEL_DELETED)
                        .set(RightHandAiModel::getUpdateBy, operator)
                        .set(RightHandAiModel::getUpdateTime, DateUtils.getNowDate()))
                ? 1
                : 0;
    }

    private int softDeleteAgent(Long agentId, String operator) {
        assertLegacyAgentUnreferenced(agentId);
        return agentService.update(Wrappers.<RightHandAgent>lambdaUpdate()
                        .eq(RightHandAgent::getId, agentId)
                        .eq(RightHandAgent::getDelFlag, NORMAL)
                        .set(RightHandAgent::getStatus, AGENT_DISABLED)
                        .set(RightHandAgent::getDelFlag, CONFIG_DELETED)
                        .set(RightHandAgent::getUpdateBy, operator)
                        .set(RightHandAgent::getUpdateTime, DateUtils.getNowDate()))
                ? 1
                : 0;
    }

    private void assertLegacyAgentUnreferenced(Long agentId) {
        RightHandAgent agent = requireAgent(agentId, true);
        List<DependencyReference> refs = new ArrayList<>();
        // PostgreSQL cannot combine FOR SHARE with COUNT(*) and uses FOR SHARE instead of MySQL's LOCK IN SHARE MODE.
        // Lock and read the matching rows once, then derive the counts from the locked result set.
        List<RightHandGenAgentPool> lockedPools = agentPoolService.list(Wrappers.<RightHandGenAgentPool>lambdaQuery()
                .select(
                        RightHandGenAgentPool::getId,
                        RightHandGenAgentPool::getBizCategoryCode,
                        RightHandGenAgentPool::getStrategy)
                .eq(RightHandGenAgentPool::getAgentCode, agent.getAgentCode())
                .eq(RightHandGenAgentPool::getDelFlag, NORMAL)
                .orderByAsc(RightHandGenAgentPool::getId)
                .last("FOR SHARE"));
        long matrixCount = lockedPools.size();
        for (var row : lockedPools) {
            if (refs.size() >= 100) break;
            refs.add(ConfiguredModelReferences.reference(
                    "GENERATION_MATRIX",
                    row.getId(),
                    row.getBizCategoryCode(),
                    row.getBizCategoryCode() + " / " + row.getStrategy(),
                    null,
                    null,
                    "AGENT_SELECTION",
                    "生成策略仍引用此智能体"));
        }
        List<RightHandProjectGenConfig> lockedProjects =
                projectGenConfigMapper.selectList(Wrappers.<RightHandProjectGenConfig>lambdaQuery()
                        .select(
                                RightHandProjectGenConfig::getId,
                                RightHandProjectGenConfig::getProjectId,
                                RightHandProjectGenConfig::getSceneCode)
                        .eq(RightHandProjectGenConfig::getAgentCode, agent.getAgentCode())
                        .eq(RightHandProjectGenConfig::getDelFlag, NORMAL)
                        .orderByAsc(RightHandProjectGenConfig::getId)
                        .last("FOR SHARE"));
        long projectCount = lockedProjects.size();
        for (var row : lockedProjects) {
            if (refs.size() >= 100) break;
            refs.add(ConfiguredModelReferences.reference(
                    "PROJECT_CONFIG",
                    row.getId(),
                    row.getSceneCode(),
                    "项目 " + row.getProjectId(),
                    null,
                    null,
                    "AGENT_SELECTION",
                    "项目生成配置仍引用此智能体"));
        }
        if (matrixCount + projectCount > 0) {
            ApiErrorDetails details = new ApiErrorDetails();
            details.setErrorCode("AGENT_IN_USE");
            details.setReason(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.45"));
            details.setTotalReferences(matrixCount + projectCount);
            details.setReferences(refs);
            throw new ServiceException(
                            Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.36"),
                            409)
                    .setClientErrorData(details);
        }
    }

    private List<Long> replaceModelId(List<Long> ids, Long targetId, Long replacementId) {
        LinkedHashSet<Long> result = new LinkedHashSet<>();
        for (Long id : ids) {
            if (Objects.equals(id, targetId)) {
                if (Objects.nonNull(replacementId)) {
                    result.add(replacementId);
                }
            } else if (Objects.nonNull(id)) {
                result.add(id);
            }
        }
        return new ArrayList<>(result);
    }

    private List<Long> parseModelIdsStrict(String json) {
        if (StrUtil.isBlank(json)) {
            return new ArrayList<>();
        }
        try {
            List<Long> parsed = JSONUtil.toList(json, Long.class);
            LinkedHashSet<Long> normalized = parsed.stream()
                    .filter(Objects::nonNull)
                    .filter(id -> id > 0)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            return new ArrayList<>(normalized);
        } catch (Exception e) {
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.37"));
        }
    }

    private Set<Long> parseModelIdsSafe(String json) {
        try {
            return new LinkedHashSet<>(parseModelIdsStrict(json));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.orchestration.impl.ai_orchestration_service_impl.15", json));
            return Collections.emptySet();
        }
    }

    private void requireConfirmed(RetireResourceRequest request) {
        if (Objects.isNull(request) || !Boolean.TRUE.equals(request.getConfirmed())) {
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.38"));
        }
    }

    private OrchestrationImpactItemVO item(String type, String label, long count, String action) {
        return new OrchestrationImpactItemVO(type, label, count, action);
    }
}
