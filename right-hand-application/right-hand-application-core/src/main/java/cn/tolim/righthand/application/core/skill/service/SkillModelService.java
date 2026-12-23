package cn.tolim.righthand.application.core.skill.service;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.billing.service.IBillingDetailQueryService;
import cn.tolim.righthand.application.core.heart.HeartModelRouteService;
import cn.tolim.righthand.application.core.model.definition.ModelSupportOverview;
import cn.tolim.righthand.application.core.model.vo.CapabilityVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillVersion;
import cn.tolim.righthand.application.core.skill.vo.SkillAdminVO;
import cn.tolim.righthand.application.core.skill.vo.SkillCatalogVO;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SkillModelService {
    private static final String NORMAL = "0";
    private static final String TEXT = "text";

    private final IRightHandAiModelService modelService;
    private final IRightHandAiProviderService providerService;
    private final IBillingDetailQueryService billingDetailQueryService;
    private final HeartModelRouteService heartModelRoutes;

    public Selection resolve(RightHandSkillVersion version, String requestedModelCode) {
        SkillModelConfiguration config = SkillModelConfiguration.from(version);
        if (!config.isValid()) {
            throw new ServiceException(Messages.get("error.application_core.skill.service.skill_model_service.1"));
        }
        Map<String, RightHandAiModel> active = activeModels(config.selectableModelCodes(), outputKind(version));
        String requested = StrUtil.trim(requestedModelCode);
        if (StrUtil.isNotBlank(requested)) {
            if (!config.selectableModelCodes().contains(requested)) {
                throw new ServiceException(Messages.get("error.application_core.skill.service.skill_model_service.2"));
            }
            if (!active.containsKey(requested)) {
                throw new ServiceException(Messages.get("error.application_core.skill.service.skill_model_service.3"));
            }
            return new Selection(requested, requested.equals(config.defaultModelCode()), config, active);
        }
        if (!active.containsKey(config.defaultModelCode()))
            throw new ServiceException(Messages.get("error.application_core.skill.service.skill_model_service.4"));
        return new Selection(config.defaultModelCode(), true, config, active);
    }

    public Selection resolveForAssistant(RightHandSkillVersion version, String requestedModelCode) {
        SkillModelConfiguration config = SkillModelConfiguration.from(version);
        if (!config.isValid())
            throw new ServiceException(Messages.get("error.application_core.skill.service.skill_model_service.1"));
        String requested = StrUtil.trim(requestedModelCode);
        String selected = StrUtil.isBlank(requested) ? config.defaultModelCode() : requested;
        if (!config.selectableModelCodes().contains(selected))
            throw new ServiceException(Messages.get("error.application_core.skill.service.skill_model_service.2"));
        Map<String, RightHandAiModel> active = activeModels(List.of(selected), outputKind(version));
        if (!active.containsKey(selected))
            throw new ServiceException(Messages.get("error.application_core.skill.service.skill_model_service.5"));
        return new Selection(selected, selected.equals(config.defaultModelCode()), config, active);
    }

    public boolean hasActiveCandidate(RightHandSkillVersion version) {
        SkillModelConfiguration config = SkillModelConfiguration.from(version);
        return config.isValid()
                && !activeModels(config.selectableModelCodes(), outputKind(version))
                        .isEmpty();
    }

    public CatalogProjection catalogProjection(RightHandSkillVersion version) {
        return catalogProjections(Map.of(0L, version)).getOrDefault(0L, new CatalogProjection(null, List.of()));
    }

    public Map<Long, CatalogProjection> catalogProjections(Map<Long, RightHandSkillVersion> versionsBySkillId) {
        if (versionsBySkillId == null || versionsBySkillId.isEmpty()) {
            return Map.of();
        }
        Set<String> codes = versionsBySkillId.values().stream()
                .flatMap(version -> SkillModelConfiguration.from(version).selectableModelCodes().stream())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<String, RightHandAiModel> active = activeModels(codes);
        Map<Long, RightHandAiProvider> providers = providers(
                active.values().stream()
                        .map(RightHandAiModel::getProviderId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet()),
                true);
        BigDecimal globalFactor = billingDetailQueryService.readGlobalPriceFactor();
        Map<Long, CatalogProjection> result = new LinkedHashMap<>();
        versionsBySkillId.forEach(
                (skillId, version) -> result.put(skillId, catalogProjection(version, active, providers, globalFactor)));
        return result;
    }

    private CatalogProjection catalogProjection(
            RightHandSkillVersion version,
            Map<String, RightHandAiModel> active,
            Map<Long, RightHandAiProvider> providers,
            BigDecimal globalFactor) {
        SkillModelConfiguration config = SkillModelConfiguration.from(version);
        if (!config.isValid()) {
            return new CatalogProjection(null, List.of());
        }
        RightHandAiModel defaultModel = active.get(config.defaultModelCode());
        String effectiveDefault = defaultModel != null
                        && compatible(defaultModel, outputKind(version))
                        && providers.containsKey(defaultModel.getProviderId())
                ? config.defaultModelCode()
                : null;
        List<SkillCatalogVO.ModelItem> items = new ArrayList<>();
        for (String code : config.selectableModelCodes()) {
            RightHandAiModel model = active.get(code);
            if (model != null && !compatible(model, outputKind(version))) model = null;
            RightHandAiProvider provider = model == null ? null : providers.get(model.getProviderId());
            if (model == null || provider == null) {
                continue;
            }
            SkillCatalogVO.ModelItem item = new SkillCatalogVO.ModelItem();
            item.setModelCode(code);
            item.setModelName(model.getModelName());
            item.setDescription(model.getRemark());
            item.setModelLogo(model.getLogoUrl());
            item.setProviderName(provider.getProviderName());
            item.setProviderLogo(provider.getLogoUrl());
            item.setDefaultModel(code.equals(effectiveDefault));
            item.setCapability(capability(model));
            item.setBilling(billingDetailQueryService.buildModelBillingDetail(
                    model, provider.getProviderName(), provider.getLogoUrl(), globalFactor));
            items.add(item);
        }
        return new CatalogProjection(effectiveDefault, List.copyOf(items));
    }

    public String firstAvailableTextModelCode() {
        return firstAvailableModelCode("TEXT");
    }

    public String firstAvailableModelCode(String outputKind) {
        String requiredType = StrUtil.blankToDefault(outputKind, "TEXT");
        return adminOptionsForOutputKind(requiredType).stream()
                .filter(option -> Boolean.TRUE.equals(option.getAvailable()))
                .map(SkillAdminVO.TextModelOption::getModelCode)
                .filter(StrUtil::isNotBlank)
                .findFirst()
                .orElse(null);
    }

    public List<SkillAdminVO.TextModelOption> adminOptions() {
        List<RightHandAiModel> models = modelService.list(Wrappers.<RightHandAiModel>lambdaQuery()
                .orderByDesc(RightHandAiModel::getPriority)
                .orderByAsc(RightHandAiModel::getId));
        if (models.isEmpty()) {
            return List.of();
        }
        Map<Long, RightHandAiProvider> providers = providers(
                models.stream()
                        .map(RightHandAiModel::getProviderId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet()),
                false);
        Map<Long, List<ModelCapabilityDefinition>> capabilities = hydrateCapabilities(models);
        BigDecimal globalFactor = billingDetailQueryService.readGlobalPriceFactor();
        return models.stream()
                .map(model -> {
                    RightHandAiProvider provider = providers.get(model.getProviderId());
                    boolean providerAvailable = provider != null
                            && NORMAL.equals(provider.getStatus())
                            && NORMAL.equals(provider.getDelFlag());
                    boolean available =
                            NORMAL.equals(model.getStatus()) && NORMAL.equals(model.getDelFlag()) && providerAvailable;
                    SkillAdminVO.TextModelOption item = new SkillAdminVO.TextModelOption();
                    item.setModelCode(model.getModelCode());
                    item.setModelName(model.getModelName());
                    item.setModelType(model.getModelType());
                    item.setCapabilityJson(model.getCapabilityJson());
                    item.setCapability(capability(model));
                    item.setCapabilities(capabilities.getOrDefault(model.getId(), List.of()).stream()
                            .map(definition -> {
                                SkillAdminVO.ModelCapabilityOption option = new SkillAdminVO.ModelCapabilityOption();
                                option.setCode(definition.getCode());
                                option.setLabel(
                                        StrUtil.blankToDefault(definition.getGenerateMode(), definition.getCode()));
                                option.setEnabled(available && !Boolean.FALSE.equals(definition.getEnabled()));
                                return option;
                            })
                            .toList());
                    item.setModelLogo(model.getLogoUrl());
                    item.setProviderName(provider == null ? null : provider.getProviderName());
                    item.setProviderLogo(provider == null ? null : provider.getLogoUrl());
                    item.setStatus(model.getStatus());
                    item.setDelFlag(model.getDelFlag());
                    item.setAvailable(available);
                    item.setUnavailableReason(available ? null : unavailableReason(model, provider));
                    if (provider != null) {
                        item.setBilling(billingDetailQueryService.buildModelBillingDetail(
                                model, provider.getProviderName(), provider.getLogoUrl(), globalFactor));
                    }
                    return item;
                })
                .toList();
    }

    public List<SkillAdminVO.TextModelOption> adminOptionsForOutputKind(String outputKind) {
        String requiredType = StrUtil.trim(outputKind);
        if (StrUtil.isBlank(requiredType)) return List.of();
        return adminOptions().stream()
                .filter(option -> requiredType.equalsIgnoreCase(StrUtil.trim(option.getModelType())))
                .toList();
    }

    public Map<String, RightHandAiModel> activeModels(Collection<String> modelCodes) {
        return activeModels(modelCodes, null);
    }

    public Map<String, RightHandAiModel> activeModels(Collection<String> modelCodes, String outputKind) {
        Set<String> codes = modelCodes == null
                ? Set.of()
                : modelCodes.stream()
                        .map(StrUtil::trim)
                        .filter(StrUtil::isNotBlank)
                        .collect(Collectors.toCollection(LinkedHashSet::new));
        if (codes.isEmpty()) {
            return Map.of();
        }
        List<RightHandAiModel> models = modelService.list(Wrappers.<RightHandAiModel>lambdaQuery()
                .in(RightHandAiModel::getModelCode, codes)
                .eq(RightHandAiModel::getStatus, NORMAL)
                .eq(RightHandAiModel::getDelFlag, NORMAL));
        hydrateCapabilities(models);
        Set<Long> providerIds = models.stream()
                .map(RightHandAiModel::getProviderId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> activeProviderIds = providers(providerIds, true).keySet();
        return models.stream()
                .filter(model -> activeProviderIds.contains(model.getProviderId()))
                .filter(model -> compatible(model, outputKind))
                .collect(Collectors.toMap(
                        RightHandAiModel::getModelCode,
                        Function.identity(),
                        (left, right) -> left,
                        LinkedHashMap::new));
    }

    public static String outputKind(RightHandSkillVersion version) {
        if (version == null || StrUtil.isBlank(version.getDefinitionJson())) return "TEXT";
        try {
            String value = JSON.parseObject(version.getDefinitionJson()).getString("outputKind");
            return StrUtil.isBlank(value) ? "TEXT" : value.toUpperCase(java.util.Locale.ROOT);
        } catch (RuntimeException error) {
            return "INVALID";
        }
    }

    public static boolean compatible(RightHandAiModel model, String outputKind) {
        if (outputKind == null) return true;
        String modelType = StrUtil.blankToDefault(model.getModelType(), "").toUpperCase(java.util.Locale.ROOT);
        return outputKind.equals(modelType);
    }

    private Map<Long, RightHandAiProvider> providers(Set<Long> ids, boolean activeOnly) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        var query = Wrappers.<RightHandAiProvider>lambdaQuery()
                .select(
                        RightHandAiProvider::getId,
                        RightHandAiProvider::getProviderName,
                        RightHandAiProvider::getLogoUrl,
                        RightHandAiProvider::getStatus,
                        RightHandAiProvider::getDelFlag)
                .in(RightHandAiProvider::getId, ids);
        if (activeOnly) {
            query.eq(RightHandAiProvider::getStatus, NORMAL).eq(RightHandAiProvider::getDelFlag, NORMAL);
        }
        return providerService.list(query).stream()
                .collect(Collectors.toMap(RightHandAiProvider::getId, Function.identity(), (left, right) -> left));
    }

    private CapabilityVO capability(RightHandAiModel model) {
        try {
            CapabilityVO capability =
                    JSON.parseObject(StrUtil.blankToDefault(model.getCapabilityJson(), "{}"), CapabilityVO.class);
            return capability == null ? new CapabilityVO() : capability;
        } catch (RuntimeException ignored) {
            return new CapabilityVO();
        }
    }

    private Map<Long, List<ModelCapabilityDefinition>> hydrateCapabilities(List<RightHandAiModel> models) {
        if (models.isEmpty()) return Map.of();
        List<String> routeKeys = models.stream()
                .map(RightHandAiModel::getHeartRouteKey)
                .filter(StrUtil::isNotBlank)
                .toList();
        Map<String, List<ModelCapabilityDefinition>> byRoute = heartModelRoutes.definitionsByRouteKey(routeKeys);
        Map<Long, List<ModelCapabilityDefinition>> result = new LinkedHashMap<>();
        for (RightHandAiModel model : models) {
            List<ModelCapabilityDefinition> definitions = byRoute.getOrDefault(
                    StrUtil.blankToDefault(model.getHeartRouteKey(), "").trim().toLowerCase(java.util.Locale.ROOT),
                    List.of());
            if (!definitions.isEmpty()) {
                result.put(model.getId(), definitions);
                ModelSupportOverview.apply(model, definitions);
            }
        }
        return result;
    }

    private String unavailableReason(RightHandAiModel model, RightHandAiProvider provider) {
        if (!NORMAL.equals(model.getDelFlag())) return "模型已删除、需替换";
        if (!NORMAL.equals(model.getStatus())) return "模型已停用、需替换";
        if (provider == null || !NORMAL.equals(provider.getDelFlag())) return "供应商已删除、需替换";
        return "供应商已停用、需替换";
    }

    public record Selection(
            String modelCode,
            boolean effectiveDefault,
            SkillModelConfiguration configuration,
            Map<String, RightHandAiModel> activeModels) {}

    public record CatalogProjection(String defaultModelCode, List<SkillCatalogVO.ModelItem> models) {}
}
