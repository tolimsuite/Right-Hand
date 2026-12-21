package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.heart.HeartModelCapabilityHydrator;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandRealModelGroupVo;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandRealModelItemVo;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.platform.service.support.ModelBillingActivationValidator;
import cn.tolim.righthand.application.core.platform.service.support.ModelConfigurationMerge;
import cn.tolim.righthand.application.core.platform.service.support.ModelReferenceGuard;
import cn.tolim.righthand.application.core.platform.support.ModelInputRequirementResolver;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class RightHandAiModelServiceImpl extends ServiceImpl<RightHandAiModelMapper, RightHandAiModel>
        implements IRightHandAiModelService {
    private static final String DEL_FLAG_NORMAL = "0";

    private static final String STATUS_NORMAL = "0";

    private static final String DEL_FLAG_DELETED = "1";

    private static final String STATUS_DISABLED = "1";

    @Autowired
    private RightHandAiModelMapper rightHandAiModelMapper;

    @Autowired
    private IRightHandAiProviderService rightHandAiProviderService;

    @Autowired
    private cn.tolim.righthand.application.core.platform.service.support.ModelConnectionStore modelConnectionStore;

    @Autowired
    private ModelReferenceGuard modelReferenceGuard;

    @Autowired
    private HeartModelCapabilityHydrator modelCapabilities;

    @Override
    public RightHandAiModel getById(Serializable id) {
        return hydrateOne(super.getById(id));
    }

    @Override
    public RightHandAiModel getOne(Wrapper<RightHandAiModel> queryWrapper, boolean throwEx) {
        return hydrateOne(super.getOne(queryWrapper, throwEx));
    }

    @Override
    public List<RightHandAiModel> list(Wrapper<RightHandAiModel> queryWrapper) {
        return hydrateAll(super.list(queryWrapper));
    }

    @Override
    public List<RightHandAiModel> listByIds(Collection<? extends Serializable> idList) {
        return hydrateAll(super.listByIds(idList));
    }

    private RightHandAiModel hydrateOne(RightHandAiModel model) {
        if (model != null) modelCapabilities.hydrate(model);
        return model;
    }

    private List<RightHandAiModel> hydrateAll(List<RightHandAiModel> models) {
        modelCapabilities.hydrate(models);
        return models;
    }

    @Override
    public RightHandAiModel selectRightHandAiModelById(Long id) {
        RightHandAiModel model = this.getOne(
                Wrappers.<RightHandAiModel>lambdaQuery()
                        .eq(RightHandAiModel::getId, id)
                        .eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL)
                        .last("limit 1"),
                false);
        if (Objects.nonNull(model)) {
            modelCapabilities.hydrate(model);
            model.setInputRequirement(ModelInputRequirementResolver.resolve(
                    model.getModelType(), model.getGenerateMode(),
                    model.getCapabilityJson(), model.getSupportsImageInput()));
        }
        return model;
    }

    @Override
    public List<RightHandAiModel> selectRightHandAiModelList(RightHandAiModel rightHandAiModel) {
        LambdaQueryWrapper<RightHandAiModel> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL);
        if (rightHandAiModel.getProviderId() != null) {
            wrapper.eq(RightHandAiModel::getProviderId, rightHandAiModel.getProviderId());
        }
        if (StrUtil.isNotBlank(rightHandAiModel.getModelCode())) {
            wrapper.like(RightHandAiModel::getModelCode, rightHandAiModel.getModelCode());
        }
        if (StrUtil.isNotBlank(rightHandAiModel.getRealModelCode())) {
            wrapper.like(RightHandAiModel::getRealModelCode, rightHandAiModel.getRealModelCode());
        }
        if (StrUtil.isNotBlank(rightHandAiModel.getModelName())) {
            wrapper.like(RightHandAiModel::getModelName, rightHandAiModel.getModelName());
        }
        if (StrUtil.isNotBlank(rightHandAiModel.getModelType())) {
            wrapper.eq(RightHandAiModel::getModelType, rightHandAiModel.getModelType());
        }
        if (StrUtil.isNotBlank(rightHandAiModel.getStatus())) {
            wrapper.eq(RightHandAiModel::getStatus, rightHandAiModel.getStatus());
        }
        wrapper.orderByDesc(RightHandAiModel::getPriority);
        List<RightHandAiModel> list = this.list(wrapper);
        modelCapabilities.hydrate(list);
        for (RightHandAiModel model : list) {
            model.setInputRequirement(ModelInputRequirementResolver.resolve(
                    model.getModelType(), model.getGenerateMode(),
                    model.getCapabilityJson(), model.getSupportsImageInput()));
        }
        if (StrUtil.isNotBlank(rightHandAiModel.getGenerateMode())) {
            list = list.stream()
                    .filter(model -> matchesGenerateMode(model, rightHandAiModel.getGenerateMode()))
                    .collect(Collectors.toList());
        }
        if (StrUtil.isNotBlank(rightHandAiModel.getInputRequirement())) {
            String target = rightHandAiModel.getInputRequirement();
            list = list.stream()
                    .filter(m -> Objects.equals(target, m.getInputRequirement()))
                    .collect(Collectors.toList());
        }
        return list;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int insertRightHandAiModel(RightHandAiModel rightHandAiModel) {
        ModelConfigurationMerge.validate(rightHandAiModel.getBillingRuleJson());
        rightHandAiModel.setDedicatedConnectionRevision(null);
        var dedicatedConnection = prepareDedicatedConnection(rightHandAiModel, null);
        rightHandAiModel.setConfigVersion(0L);
        validateModelCodeNotBlank(rightHandAiModel.getModelCode());
        validateAndNormalizeApiSuffix(rightHandAiModel);
        ModelBillingActivationValidator.validateIfRequiredAndEnabled(rightHandAiModel);
        validateOfficialIdentity(rightHandAiModel, null);
        validateModelCodeUnique(rightHandAiModel.getModelCode(), null);
        rightHandAiModel.setCreateTime(DateUtils.getNowDate());
        rightHandAiModel.setCreateBy(currentUsername());
        try {
            if (!this.save(rightHandAiModel)) return 0;
            if (dedicatedConnection != null) {
                modelConnectionStore.save(
                        rightHandAiModel.getId(),
                        rightHandAiModel.getDedicatedConnectionRevision(),
                        dedicatedConnection);
            }
            return 1;
        } catch (DuplicateKeyException e) {
            log.error(
                    Messages.get(
                            "log.application_core.platform.service.impl.right_hand_ai_model_service_impl.1",
                            rightHandAiModel.getModelCode()),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_model_service_impl.1"));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int updateRightHandAiModel(RightHandAiModel rightHandAiModel) {
        validateModelCodeNotBlank(rightHandAiModel.getModelCode());
        validateAndNormalizeApiSuffix(rightHandAiModel);
        validateModelCodeUnique(rightHandAiModel.getModelCode(), rightHandAiModel.getId());
        RightHandAiModel before = this.getOne(
                Wrappers.<RightHandAiModel>lambdaQuery()
                        .select(
                                RightHandAiModel::getId,
                                RightHandAiModel::getStatus,
                                RightHandAiModel::getBillingMode,
                                RightHandAiModel::getProviderId,
                                RightHandAiModel::getModelCode,
                                RightHandAiModel::getRealModelCode,
                                RightHandAiModel::getBillingRuleJson,
                                RightHandAiModel::getCostCredits,
                                RightHandAiModel::getConfigVersion,
                                RightHandAiModel::getDedicatedConnectionEnabled,
                                RightHandAiModel::getDedicatedConnectionRevision)
                        .eq(RightHandAiModel::getId, rightHandAiModel.getId())
                        .last("limit 1"),
                false);
        if (Objects.isNull(before)) {
            log.error(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_ai_model_service_impl.2",
                    rightHandAiModel.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"));
        }
        validateOfficialIdentity(rightHandAiModel, before);
        long expectedVersion = before.getConfigVersion() == null ? 0L : before.getConfigVersion();
        if (rightHandAiModel.getConfigVersion() != null && rightHandAiModel.getConfigVersion() != expectedVersion) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_ai_model_service_impl.3",
                    rightHandAiModel.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_model_service_impl.2"));
        }
        rightHandAiModel.setDedicatedConnectionRevision(null);
        var dedicatedConnection = prepareDedicatedConnection(rightHandAiModel, before);
        if (rightHandAiModel.getBillingRuleJson() != null) {
            rightHandAiModel.setBillingRuleJson(
                    ModelConfigurationMerge.merge(before.getBillingRuleJson(), rightHandAiModel.getBillingRuleJson()));
        }
        RightHandAiModel effective = mergeBillingFields(before, rightHandAiModel);
        ModelBillingActivationValidator.validateUpdate(before, effective);
        rightHandAiModel.setUpdateTime(DateUtils.getNowDate());
        rightHandAiModel.setUpdateBy(currentUsername());
        try {
            rightHandAiModel.setConfigVersion(Math.addExact(expectedVersion, 1L));
            boolean updated = this.update(
                    rightHandAiModel,
                    Wrappers.<RightHandAiModel>lambdaUpdate()
                            .eq(RightHandAiModel::getId, rightHandAiModel.getId())
                            .eq(RightHandAiModel::getConfigVersion, expectedVersion));
            if (!updated) {
                log.info(Messages.get(
                        "log.application_core.platform.service.impl.right_hand_ai_model_service_impl.4",
                        rightHandAiModel.getId()));
                throw new ServiceException(Messages.get(
                        "error.application_core.platform.service.impl.right_hand_ai_model_service_impl.2"));
            }
            if (dedicatedConnection != null) {
                modelConnectionStore.save(
                        rightHandAiModel.getId(),
                        rightHandAiModel.getDedicatedConnectionRevision(),
                        dedicatedConnection);
            }
            return 1;
        } catch (DuplicateKeyException e) {
            log.error(
                    Messages.get(
                            "log.application_core.platform.service.impl.right_hand_ai_model_service_impl.5",
                            rightHandAiModel.getId(),
                            rightHandAiModel.getModelCode()),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_model_service_impl.1"));
        }
    }

    private cn.tolim.righthand.application.core.platform.service.support.ModelConnectionStore.Connection
            prepareDedicatedConnection(RightHandAiModel update, RightHandAiModel before) {
        Long revision = before == null ? null : before.getDedicatedConnectionRevision();
        boolean enabled = update.getDedicatedConnectionEnabled() == null
                ? before != null && Boolean.TRUE.equals(before.getDedicatedConnectionEnabled())
                : Boolean.TRUE.equals(update.getDedicatedConnectionEnabled());
        String url = update.getDedicatedBaseUrl();
        String apiKey = update.getDedicatedApiKey();
        boolean replaceKey = apiKey != null && !apiKey.isBlank();
        if (url == null && !replaceKey) {
            if (enabled && revision == null)
                throw new ServiceException(Messages.get(
                        "error.application_core.platform.service.impl.right_hand_ai_model_service_impl.3"));
            return null;
        }
        var previous = revision == null ? null : modelConnectionStore.load(before.getId(), revision);
        if (url == null && previous != null) url = previous.baseUrl();
        if (!replaceKey && previous != null) apiKey = previous.apiKey();
        var connection = modelConnectionStore.validate(url, apiKey);
        if (connection.equals(previous)) return null;
        update.setDedicatedConnectionRevision(revision == null ? 1L : Math.incrementExact(revision));
        return connection;
    }

    private void validateAndNormalizeApiSuffix(RightHandAiModel rightHandAiModel) {
        if (Objects.isNull(rightHandAiModel) || StrUtil.isBlank(rightHandAiModel.getApiSuffix())) {
            return;
        }
        try {
            rightHandAiModel.setApiSuffix(ProviderEndpointUtils.normalizeSubmitPath(rightHandAiModel.getApiSuffix()));
        } catch (IllegalArgumentException ex) {
            log.error(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_ai_model_service_impl.6",
                    rightHandAiModel.getModelCode(),
                    ex.getMessage()));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_model_service_impl.4"));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int deleteRightHandAiModelByIds(Long[] ids) {
        modelReferenceGuard.assertDeletable(ids == null ? null : Arrays.asList(ids));
        if (ids.length == 0) return 0;
        return this.update(Wrappers.<RightHandAiModel>lambdaUpdate()
                        .in(RightHandAiModel::getId, Arrays.asList(ids))
                        .eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL)
                        .set(RightHandAiModel::getStatus, STATUS_DISABLED)
                        .set(RightHandAiModel::getDelFlag, DEL_FLAG_DELETED)
                        .set(RightHandAiModel::getUpdateBy, currentUsername())
                        .set(RightHandAiModel::getUpdateTime, DateUtils.getNowDate()))
                ? 1
                : 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int deleteRightHandAiModelById(Long id) {
        modelReferenceGuard.assertDeletable(Arrays.asList(id));
        return this.update(Wrappers.<RightHandAiModel>lambdaUpdate()
                        .eq(RightHandAiModel::getId, id)
                        .eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL)
                        .set(RightHandAiModel::getStatus, STATUS_DISABLED)
                        .set(RightHandAiModel::getDelFlag, DEL_FLAG_DELETED)
                        .set(RightHandAiModel::getUpdateBy, currentUsername())
                        .set(RightHandAiModel::getUpdateTime, DateUtils.getNowDate()))
                ? 1
                : 0;
    }

    @Override
    public List<RightHandRealModelGroupVo> selectRealModelOverview(String keyword) {
        List<RightHandAiModel> models = this.list(Wrappers.<RightHandAiModel>lambdaQuery()
                .select(
                        RightHandAiModel::getId,
                        RightHandAiModel::getModelCode,
                        RightHandAiModel::getModelName,
                        RightHandAiModel::getRealModelCode,
                        RightHandAiModel::getModelType,
                        RightHandAiModel::getGenerateMode,
                        RightHandAiModel::getProviderId,
                        RightHandAiModel::getStatus,
                        RightHandAiModel::getPriority)
                .eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL)
                .orderByDesc(RightHandAiModel::getPriority));
        if (CollectionUtil.isEmpty(models)) {
            return new ArrayList<>();
        }
        Map<Long, String> providerNames = loadProviderNames();
        Map<String, List<RightHandAiModel>> grouped = new LinkedHashMap<>();
        for (RightHandAiModel model : models) {
            String effectiveCode = resolveEffectiveRealCode(model.getRealModelCode(), model.getModelCode());
            grouped.computeIfAbsent(effectiveCode, k -> new ArrayList<>()).add(model);
        }
        String searchKey = StrUtil.isBlank(keyword) ? null : keyword.trim().toLowerCase();
        List<RightHandRealModelGroupVo> groups = new ArrayList<>();
        for (Map.Entry<String, List<RightHandAiModel>> entry : grouped.entrySet()) {
            if (Objects.nonNull(searchKey) && !matchesKeyword(entry.getKey(), entry.getValue(), searchKey)) {
                continue;
            }
            groups.add(buildRealModelGroup(entry.getKey(), entry.getValue(), providerNames));
        }
        groups.sort((a, b) -> {
            int multi = Integer.compare(b.getTotalCount(), a.getTotalCount());
            if (multi != 0) {
                return multi;
            }
            return a.getRealModelCode().compareToIgnoreCase(b.getRealModelCode());
        });
        return groups;
    }

    private void validateModelCodeNotBlank(String modelCode) {
        if (StrUtil.isBlank(modelCode)) {
            log.error(Messages.get("log.application_core.platform.service.impl.right_hand_ai_model_service_impl.7"));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_model_service_impl.5"));
        }
    }

    private void validateOfficialIdentity(RightHandAiModel update, RightHandAiModel before) {
        Long ownerId = update.getProviderId() != null
                ? update.getProviderId()
                : before == null ? null : before.getProviderId();
        if (ownerId == null) return;
        RightHandAiProvider provider = rightHandAiProviderService.getById(ownerId);
        if (provider == null || !"OFFICIAL".equals(provider.getProviderCategory())) return;
        String code =
                update.getModelCode() != null ? update.getModelCode() : before == null ? null : before.getModelCode();
        String real = update.getRealModelCode() != null
                ? update.getRealModelCode()
                : before == null ? null : before.getRealModelCode();
        if (before != null
                && Objects.equals(before.getProviderId(), ownerId)
                && Objects.equals(before.getModelCode(), code)
                && Objects.equals(before.getRealModelCode(), real)) return;
        if (code == null
                || code.isBlank()
                || !code.equals(real)
                || !code.equals(code.strip())
                || code.codePointCount(0, code.length()) > 100
                || code.chars().anyMatch(Character::isISOControl)) {
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_model_service_impl.6"));
        }
        RightHandAiModel conflict = rightHandAiModelMapper.selectOfficialIdentityConflict(real, update.getId());
        if (conflict != null) {
            RightHandAiProvider conflictOwner = rightHandAiProviderService.getById(conflict.getProviderId());
            String owner =
                    conflictOwner == null ? String.valueOf(conflict.getProviderId()) : conflictOwner.getProviderName();
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_model_service_impl.7"));
        }
    }

    private void validateModelCodeUnique(String modelCode, Long selfId) {
        RightHandAiModel exist = this.getOne(
                Wrappers.<RightHandAiModel>lambdaQuery()
                        .select(RightHandAiModel::getId, RightHandAiModel::getModelCode)
                        .eq(RightHandAiModel::getModelCode, modelCode)
                        .eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL)
                        .last("limit 1"),
                false);
        if (Objects.nonNull(exist) && !Objects.equals(exist.getId(), selfId)) {
            log.error(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_ai_model_service_impl.8",
                    modelCode,
                    exist.getId(),
                    selfId));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_model_service_impl.1"));
        }
    }

    private boolean isEnabled(String status) {
        return Objects.equals(STATUS_NORMAL, status);
    }

    private RightHandAiModel mergeBillingFields(RightHandAiModel before, RightHandAiModel update) {
        RightHandAiModel effective = new RightHandAiModel();
        effective.setStatus(update.getStatus() == null ? before.getStatus() : update.getStatus());
        effective.setBillingMode(update.getBillingMode() == null ? before.getBillingMode() : update.getBillingMode());
        effective.setBillingRuleJson(
                update.getBillingRuleJson() == null ? before.getBillingRuleJson() : update.getBillingRuleJson());
        effective.setCostCredits(update.getCostCredits() == null ? before.getCostCredits() : update.getCostCredits());
        return effective;
    }

    private String resolveEffectiveRealCode(String realModelCode, String modelCode) {
        return StrUtil.isBlank(realModelCode) ? StrUtil.trim(modelCode) : StrUtil.trim(realModelCode);
    }

    private Map<Long, String> loadProviderNames() {
        List<RightHandAiProvider> providers =
                rightHandAiProviderService.list(Wrappers.<RightHandAiProvider>lambdaQuery()
                        .select(RightHandAiProvider::getId, RightHandAiProvider::getProviderName)
                        .eq(RightHandAiProvider::getDelFlag, DEL_FLAG_NORMAL));
        Map<Long, String> names = new LinkedHashMap<>();
        for (RightHandAiProvider provider : providers) {
            names.put(provider.getId(), provider.getProviderName());
        }
        return names;
    }

    private boolean matchesKeyword(String effectiveCode, List<RightHandAiModel> members, String searchKey) {
        if (StrUtil.isNotBlank(effectiveCode) && effectiveCode.toLowerCase().contains(searchKey)) {
            return true;
        }
        for (RightHandAiModel member : members) {
            if (StrUtil.isNotBlank(member.getModelCode())
                    && member.getModelCode().toLowerCase().contains(searchKey)) {
                return true;
            }
            if (StrUtil.isNotBlank(member.getModelName())
                    && member.getModelName().toLowerCase().contains(searchKey)) {
                return true;
            }
        }
        return false;
    }

    private RightHandRealModelGroupVo buildRealModelGroup(
            String effectiveCode, List<RightHandAiModel> members, Map<Long, String> providerNames) {
        RightHandRealModelGroupVo group = new RightHandRealModelGroupVo();
        group.setRealModelCode(effectiveCode);
        group.setModelType(members.get(0).getModelType());
        group.setTotalCount(members.size());
        int activeCount = 0;
        List<RightHandRealModelItemVo> items = new ArrayList<>();
        for (RightHandAiModel member : members) {
            if (isEnabled(member.getStatus())) {
                activeCount++;
            }
            RightHandRealModelItemVo item = new RightHandRealModelItemVo();
            item.setId(member.getId());
            item.setModelCode(member.getModelCode());
            item.setModelName(member.getModelName());
            item.setRealModelCode(member.getRealModelCode());
            item.setModelType(member.getModelType());
            item.setGenerateMode(member.getGenerateMode());
            item.setProviderId(member.getProviderId());
            item.setProviderName(providerNames.get(member.getProviderId()));
            item.setStatus(member.getStatus());
            item.setPriority(member.getPriority());
            items.add(item);
        }
        group.setActiveCount(activeCount);
        group.setModels(items);
        return group;
    }

    private static boolean matchesGenerateMode(RightHandAiModel model, String requested) {
        if (model.getCapabilities() != null && !model.getCapabilities().isEmpty()) {
            return model.getCapabilities().stream()
                    .filter(capability -> Boolean.TRUE.equals(capability.getEnabled()))
                    .anyMatch(capability -> Objects.equals(capability.getGenerateMode(), requested));
        }
        return Objects.equals(model.getGenerateMode(), requested);
    }

    private String currentUsername() {
        try {
            return SecurityUtils.getUsername();
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_ai_model_service_impl.9", e.getMessage()));
            return null;
        }
    }
}
