package cn.tolim.righthand.application.core.model.definition;

import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelFuncConfig;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelProtocolBinding;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelFuncConfigService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.platform.support.ModelInputRequirementResolver;
import cn.tolim.righthand.application.core.relay.OfficialRelayService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.github.pagehelper.PageHelper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ModelManagementQueryService {
    private static final List<String> SKU_FIELDS = List.of(
            "skuCode",
            "enabled",
            "meterType",
            "price",
            "pricePerSecond",
            "pricePerChar",
            "fixedSurcharge",
            "outputPixelsPerUnit",
            "inputPricePerMillion",
            "outputPricePerMillion");

    private final IRightHandAiProviderService providers;
    private final IRightHandAiModelService models;
    private final IRightHandAiModelFuncConfigService pools;
    private final ModelDefinitionService definitions;
    private final OfficialRelayService relay;
    private final cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelMapper modelMapper;

    public List<ProviderRow> providers() {
        List<RightHandAiProvider> rows = providers.list(Wrappers.<RightHandAiProvider>lambdaQuery()
                .select(
                        RightHandAiProvider::getId,
                        RightHandAiProvider::getProviderName,
                        RightHandAiProvider::getProviderCode,
                        RightHandAiProvider::getLogoUrl,
                        RightHandAiProvider::getStatus,
                        RightHandAiProvider::getProviderCategory,
                        RightHandAiProvider::getDisplayOrder,
                        RightHandAiProvider::getIntegrationType,
                        RightHandAiProvider::getNewApiSystemTokenEnabled,
                        RightHandAiProvider::getNewApiGroup,
                        RightHandAiProvider::getNewApiTokenId)
                .eq(RightHandAiProvider::getDelFlag, "0"));
        Map<Long, Long> counts = models
                .listMaps(Wrappers.<RightHandAiModel>query()
                        .select("provider_id", "COUNT(*) AS model_count")
                        .eq("del_flag", "0")
                        .groupBy("provider_id"))
                .stream()
                .filter(row -> row.get("provider_id") instanceof Number)
                .collect(Collectors.toMap(
                        row -> ((Number) row.get("provider_id")).longValue(),
                        row -> ((Number) row.get("model_count")).longValue()));
        return rows.stream()
                .map(row -> new ProviderRow(
                        row.getId(),
                        row.getProviderName(),
                        row.getProviderCode(),
                        row.getLogoUrl(),
                        row.getStatus(),
                        row.getProviderCategory(),
                        row.getDisplayOrder(),
                        row.getIntegrationType(),
                        row.getNewApiSystemTokenEnabled(),
                        row.getNewApiGroup(),
                        row.getNewApiTokenId(),
                        counts.getOrDefault(row.getId(), 0L)))
                .toList();
    }

    public ModelPage page(
            Long providerId,
            int page,
            int pageSize,
            String type,
            String mode,
            String input,
            String poolId,
            String keyword) {
        if (providerId == null || providerId <= 0 || page < 1 || page > 100_000 || pageSize < 1 || pageSize > 50) {
            throw new ServiceException(
                    Messages.get("error.application_core.model.definition.model_management_query_service.1"), 400);
        }
        boolean byInput = hasText(input);
        boolean byPool = hasText(poolId);

        if (byPool && !"unbound".equals(poolId)) {
            try {
                long numericPool = Long.parseLong(poolId);
                if (numericPool <= 0) throw new NumberFormatException();
            } catch (NumberFormatException ex) {
                throw new ServiceException(
                        Messages.get("error.application_core.model.definition.model_management_query_service.2"), 400);
            }
        }
        var query = Wrappers.<RightHandAiModel>lambdaQuery()
                .eq(RightHandAiModel::getProviderId, providerId)
                .eq(RightHandAiModel::getDelFlag, "0")
                .eq(hasText(type), RightHandAiModel::getModelType, type)
                .eq(hasText(mode), RightHandAiModel::getGenerateMode, mode)
                .orderByDesc(RightHandAiModel::getPriority)
                .orderByAsc(RightHandAiModel::getId);
        if (hasText(keyword)) {
            String term = keyword.trim();
            if (term.length() > 128)
                throw new ServiceException(
                        Messages.get("error.application_core.model.definition.model_management_query_service.3"), 400);
            query.apply(
                    "(STRPOS(LOWER(model_name), LOWER({0})) > 0 OR STRPOS(LOWER(model_code), LOWER({0})) > 0"
                            + " OR STRPOS(LOWER(real_model_code), LOWER({0})) > 0)",
                    term);
        }

        List<RightHandAiModel> rows;
        long total;
        if (byInput) {
            List<RightHandAiModel> candidates = models.list(projectRows(query));
            if (byPool) {
                Set<Long> poolIds = Set.copyOf(modelMapper.selectManagementIds(
                        providerId, type, mode, null, poolId, hasText(keyword) ? keyword.trim() : null));
                candidates = candidates.stream()
                        .filter(row -> poolIds.contains(row.getId()))
                        .toList();
            }
            definitions.preloadForManagement(candidates);
            List<RightHandAiModel> filtered = candidates.stream()
                    .filter(row -> Objects.equals(input, inputRequirement(row, row.getCapabilities())))
                    .toList();
            total = filtered.size();
            long from = Math.min((long) (page - 1) * pageSize, total);
            long to = Math.min(from + pageSize, total);
            rows = new ArrayList<>(filtered.subList((int) from, (int) to));
        } else if (!byPool) {
            var result = PageHelper.startPage(page, pageSize)
                    .<RightHandAiModel>doSelectPage(() -> models.list(projectRows(query)));
            rows = result.getResult();
            total = result.getTotal();
        } else {
            String term = hasText(keyword) ? keyword.trim() : null;
            var filtered = PageHelper.startPage(page, pageSize)
                    .<Long>doSelectPage(
                            () -> modelMapper.selectManagementIds(providerId, type, mode, null, poolId, term));
            total = filtered.getTotal();
            rows = filtered.isEmpty()
                    ? List.of()
                    : models.list(projectRows(Wrappers.<RightHandAiModel>lambdaQuery())
                            .in(RightHandAiModel::getId, filtered.getResult())
                            .eq(RightHandAiModel::getProviderId, providerId)
                            .eq(RightHandAiModel::getDelFlag, "0")
                            .orderByDesc(RightHandAiModel::getPriority)
                            .orderByAsc(RightHandAiModel::getId));
        }
        if (!byInput) definitions.preloadForManagement(rows);
        Set<Long> relayIds = relay.activeOfficialPageIds(rows);
        return new ModelPage(
                rows.stream()
                        .map(row -> modelRow(row, relayIds.contains(row.getId())))
                        .toList(),
                total);
    }

    private static LambdaQueryWrapper<RightHandAiModel> projectRows(LambdaQueryWrapper<RightHandAiModel> query) {
        return query.select(
                RightHandAiModel::getId,
                RightHandAiModel::getProviderId,
                RightHandAiModel::getModelName,
                RightHandAiModel::getModelCode,
                RightHandAiModel::getRealModelCode,
                RightHandAiModel::getLogoUrl,
                RightHandAiModel::getRemark,
                RightHandAiModel::getModelType,
                RightHandAiModel::getGenerateMode,
                RightHandAiModel::getStatus,
                RightHandAiModel::getConfigVersion,
                RightHandAiModel::getProtocol,
                RightHandAiModel::getApiSuffix,
                RightHandAiModel::getIsFree,
                RightHandAiModel::getBillingMode,
                RightHandAiModel::getBillingMultiplier,
                RightHandAiModel::getCostCredits,
                RightHandAiModel::getBillingRuleJson,
                RightHandAiModel::getInvocationMode,
                RightHandAiModel::getHeartRouteKey);
    }

    public PoolListing pools(List<Long> ids) {
        if (ids != null && (ids.size() > 50 || ids.stream().anyMatch(id -> id == null || id <= 0))) {
            throw new ServiceException(
                    Messages.get("error.application_core.model.definition.model_management_query_service.4"), 400);
        }
        return poolListing(
                ids == null || ids.isEmpty()
                        ? List.of()
                        : models.list(Wrappers.<RightHandAiModel>lambdaQuery()
                                .select(RightHandAiModel::getId, RightHandAiModel::getModelType)
                                .in(RightHandAiModel::getId, ids)
                                .eq(RightHandAiModel::getDelFlag, "0")));
    }

    private PoolListing poolListing(Collection<RightHandAiModel> rows) {
        List<RightHandAiModelFuncConfig> configurations = pools.list(Wrappers.<RightHandAiModelFuncConfig>lambdaQuery()
                .select(
                        RightHandAiModelFuncConfig::getId,
                        RightHandAiModelFuncConfig::getFuncName,
                        RightHandAiModelFuncConfig::getStatus,
                        RightHandAiModelFuncConfig::getModelType,
                        RightHandAiModelFuncConfig::getModelIds)
                .eq(RightHandAiModelFuncConfig::getDelFlag, "0")
                .orderByDesc(RightHandAiModelFuncConfig::getId));
        Map<Long, String> modelTypes = new HashMap<>();
        rows.forEach(row -> modelTypes.put(row.getId(), row.getModelType()));
        Map<Long, List<Long>> memberships = new HashMap<>();
        if (!modelTypes.isEmpty()) {
            for (RightHandAiModelFuncConfig pool : configurations) {
                for (Long id : poolModelIds(pool.getModelIds())) {
                    if (modelTypes.containsKey(id) && Objects.equals(pool.getModelType(), modelTypes.get(id))) {
                        memberships
                                .computeIfAbsent(id, ignored -> new ArrayList<>())
                                .add(pool.getId());
                    }
                }
            }
        }
        return new PoolListing(
                configurations.stream()
                        .map(p -> new PoolOption(p.getId(), p.getFuncName(), p.getStatus()))
                        .toList(),
                memberships);
    }

    private static List<Long> poolModelIds(String json) {
        if (!hasText(json)) return List.of();
        try {
            return JSONUtil.toList(json, Long.class).stream()
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    private static ModelRow modelRow(RightHandAiModel row, boolean relayed) {
        var structured = Boolean.TRUE.equals(row.getStructuredCapabilities()) ? row.getCapabilities() : null;
        return new ModelRow(
                row.getId(),
                row.getProviderId(),
                row.getModelName(),
                row.getModelCode(),
                row.getRealModelCode(),
                row.getLogoUrl(),
                row.getRemark(),
                row.getModelType(),
                row.getGenerateMode(),
                inputRequirement(row, structured),
                row.getStatus(),
                row.getConfigVersion(),
                row.getProtocol(),
                row.getInvocationMode(),
                row.getHeartRouteKey(),
                row.getIsFree(),
                row.getBillingMode(),
                row.getBillingMultiplier(),
                row.getCostCredits(),
                compactRuleJson(row.getBillingRuleJson()),
                row.getCapabilities().stream()
                        .map(ModelManagementQueryService::capability)
                        .toList(),
                relayed);
    }

    private static Capability capability(ModelCapabilityDefinition definition) {
        return new Capability(
                definition.getCode(),
                definition.getLabel(),
                definition.getGenerateMode(),
                definition.getEnabled(),
                ModelManagementInputs.describe(definition),
                definition.getBindings().stream()
                        .map(ModelManagementQueryService::route)
                        .toList());
    }

    private static Route route(ModelProtocolBinding binding) {
        return new Route(
                binding.getProtocol(),
                binding.getEnabled(),
                binding.getBillingMode(),
                binding.getCostCredits(),
                compactRule(binding.getBillingRule()));
    }

    private static String compactRuleJson(String value) {
        if (!hasText(value)) return null;
        try {
            return JSON.toJSONString(compactRule(JSON.parseObject(value)));
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static Map<String, Object> compactRule(Map<String, Object> rule) {
        if (rule == null) return null;
        Map<String, Object> result = new LinkedHashMap<>();
        if (rule.containsKey("meterType")) result.put("meterType", rule.get("meterType"));
        if (rule.get("skus") instanceof List<?> skus) {
            result.put(
                    "skus",
                    skus.stream()
                            .filter(Map.class::isInstance)
                            .map(item -> {
                                Map<?, ?> original = (Map<?, ?>) item;
                                Map<String, Object> sku = new LinkedHashMap<>();
                                for (String field : SKU_FIELDS) {
                                    if (original.containsKey(field)) sku.put(field, original.get(field));
                                }
                                if (!(sku.get("skuCode") instanceof String code) || code.isBlank()) {
                                    sku.put(
                                            "summaryKey",
                                            cn.hutool.crypto.digest.DigestUtil.sha256Hex(JSON.toJSONString(original)));
                                }
                                return sku;
                            })
                            .toList());
        }
        return result;
    }

    static String inputRequirement(RightHandAiModel row, List<ModelCapabilityDefinition> structured) {
        if ("video".equals(row.getModelType()) && structured != null) {
            var requirements = structured.stream()
                    .filter(cap -> Boolean.TRUE.equals(cap.getEnabled())
                            && cap.getBindings().stream().anyMatch(b -> Boolean.TRUE.equals(b.getEnabled())))
                    .map(cap -> ModelManagementInputs.videoRequirement(cap.getGenerateMode()))
                    .collect(Collectors.toSet());
            if (requirements.size() == 1) return requirements.iterator().next();
            if (requirements.equals(Set.of("text_only", "image_required"))) return "image_optional";
            if (!requirements.isEmpty()) return "by_capability";
        }
        if ("image".equals(row.getModelType()) && structured != null && !structured.isEmpty()) {
            var modes = structured.stream()
                    .filter(cap -> Boolean.TRUE.equals(cap.getEnabled())
                            && cap.getBindings().stream()
                                    .anyMatch(binding -> Boolean.TRUE.equals(binding.getEnabled())))
                    .map(ModelCapabilityDefinition::getGenerateMode)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            boolean acceptsImage = modes.stream().anyMatch(mode -> mode.startsWith("image_"));
            if (modes.contains("text_to_image")) {
                return acceptsImage
                        ? ModelInputRequirementResolver.IMAGE_OPTIONAL
                        : ModelInputRequirementResolver.TEXT_ONLY;
            }
            if (acceptsImage) {
                return ModelInputRequirementResolver.IMAGE_REQUIRED;
            }
        }
        return ModelInputRequirementResolver.resolve(
                row.getModelType(), row.getGenerateMode(), row.getCapabilityJson(), row.getSupportsImageInput());
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    public record ProviderRow(
            Long id,
            String providerName,
            String providerCode,
            String logoUrl,
            String status,
            String providerCategory,
            Integer displayOrder,
            String integrationType,
            Boolean newApiSystemTokenEnabled,
            String newApiGroup,
            Long newApiTokenId,
            long modelCount) {}

    public record ModelPage(List<ModelRow> rows, long total) {}

    public record ModelRow(
            Long id,
            Long providerId,
            String modelName,
            String modelCode,
            String realModelCode,
            String logoUrl,
            String remark,
            String modelType,
            String generateMode,
            String inputRequirement,
            String status,
            Long configVersion,
            String protocol,
            String invocationMode,
            String heartRouteKey,
            Boolean isFree,
            String billingMode,
            BigDecimal billingMultiplier,
            BigDecimal costCredits,
            String billingRuleJson,
            List<Capability> capabilities,
            boolean relayed) {}

    public record Capability(
            String code,
            String label,
            String generateMode,
            Boolean enabled,
            List<String> inputDescriptions,
            List<Route> bindings) {}

    public record Route(
            String protocol,
            Boolean enabled,
            String billingMode,
            BigDecimal costCredits,
            Map<String, Object> billingRule) {}

    public record PoolOption(Long id, String funcName, String status) {}

    public record PoolListing(List<PoolOption> pools, Map<Long, List<Long>> modelPools) {}
}
