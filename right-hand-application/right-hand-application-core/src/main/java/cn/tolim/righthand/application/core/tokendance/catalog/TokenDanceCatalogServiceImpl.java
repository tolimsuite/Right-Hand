package cn.tolim.righthand.application.core.tokendance.catalog;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.billing.model.BillingRule;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.upgrade.util.VersionCompareUtil;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class TokenDanceCatalogServiceImpl implements ITokenDanceCatalogService {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final IRightHandAiModelService models;
    private final IRightHandAiProviderService providers;
    private final TokenDanceCatalogManager catalogManager;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelDefinitionService modelDefinitions;

    private static final Map<String, String> PATHS = Map.ofEntries(
            Map.entry("openai:chat-completions", "/gateway/v1/chat/completions"),
            Map.entry("openai:responses", "/gateway/v1/responses"),
            Map.entry("anthropic:messages", "/gateway/v1/messages"),
            Map.entry("ark:image-generations", "/gateway/ark/v3/images/generations"),
            Map.entry("openai:image-generations", "/gateway/v1/images/generations"),
            Map.entry("seedance:generations", "/gateway/ark/v3/generations/tasks"),
            Map.entry("kling:text2video", "/gateway/kling/v1/text2video"),
            Map.entry("kling:image2video", "/gateway/kling/v1/image2video"),
            Map.entry("kling:omni-video", "/gateway/kling/v1/omni-video"),
            Map.entry("wan3:video-synthesis", "/gateway/alibaba/wan3/v1/video-synthesis"),
            Map.entry("happyhorse:video-synthesis", "/gateway/alibaba/happyhorse/v1/video-synthesis"),
            Map.entry("minimax:video_generation_v2", "/gateway/minimax/v2/video_generation"),
            Map.entry("ark:tts", "/gateway/ark/v3/tts/unidirectional"),
            Map.entry("ark:tts_ws", "/gateway/ark/v3/tts/bidirection"));

    private static final Set<String> SUPPORTED_FEATURES = supportedFeatures();

    public TokenDanceCatalogServiceImpl(
            IRightHandAiModelService models,
            IRightHandAiProviderService providers,
            TokenDanceCatalogManager catalogManager) {
        this.models = models;
        this.providers = providers;
        this.catalogManager = catalogManager;
    }

    @Override
    public List<JsonNode> list(String keyword, Long providerId) {
        TokenDanceCatalogSnapshot snapshot = catalogManager.current(true);
        if (providerId != null) requireProvider(providerId);
        Map<String, List<RightHandAiModel>> imported = providerId == null
                ? Map.of()
                : models
                        .list(Wrappers.<RightHandAiModel>lambdaQuery()
                                .eq(RightHandAiModel::getProviderId, providerId)
                                .eq(RightHandAiModel::getDelFlag, "0"))
                        .stream()
                        .collect(java.util.stream.Collectors.groupingBy(
                                model -> StrUtil.blankToDefault(model.getRealModelCode(), model.getModelCode())));
        String term = StrUtil.blankToDefault(keyword, "").trim().toLowerCase(Locale.ROOT);
        List<JsonNode> result = new ArrayList<>();
        for (JsonNode entry : snapshot.entries().values()) {
            if (!term.isEmpty()
                    && !(entry.path("modelId").asText() + " "
                                    + entry.path("name").asText())
                            .toLowerCase(Locale.ROOT)
                            .contains(term)) continue;
            ObjectNode summary = ((ObjectNode) entry).deepCopy();
            summary.remove("items");
            summary.put("costItemCount", entry.path("items").size());
            summary.put("priceType", "model_call_cost");
            summary.put("currency", "CNY");
            String modelId = entry.path("modelId").asText();
            summary.put("verificationStatus", snapshot.capabilities().modelVerificationStatus(modelId));
            summary.put("catalogVersion", snapshot.catalogVersion());
            summary.put("catalogSource", snapshot.source());
            ObjectNode pricingByProtocol = MAPPER.createObjectNode();
            ObjectNode compatibilityByProtocol = MAPPER.createObjectNode();
            boolean allPricingComplete = true;
            for (String protocol : values(entry.path("supportedProtocols"))) {
                boolean complete = compile(snapshot, entry, protocol).complete();
                pricingByProtocol.put(protocol, complete);
                compatibilityByProtocol.set(
                        protocol, compatibility(snapshot, entry, protocol, providerId, complete, imported));
                allPricingComplete &= complete;
            }
            summary.set("pricingCompleteByProtocol", pricingByProtocol);
            summary.set("compatibilityByProtocol", compatibilityByProtocol);
            summary.put("pricingComplete", allPricingComplete);
            result.add(summary);
        }
        return result;
    }

    @Override
    public JsonNode detail(String modelId) {
        TokenDanceCatalogSnapshot snapshot = catalogManager.current(true);
        ObjectNode result = ((ObjectNode) requireEntry(snapshot, modelId)).deepCopy();
        ObjectNode protocols = MAPPER.createObjectNode();
        for (String protocol : values(result.path("supportedProtocols"))) {
            boolean pricingComplete = compile(snapshot, result, protocol).complete();
            protocols.set(
                    protocol,
                    MAPPER.valueToTree(
                            pricingAwareEvidence(snapshot.capabilities().resolve(modelId, protocol), pricingComplete)));
        }
        result.set("capabilityEvidence", protocols);
        ObjectNode compatibilityByProtocol = MAPPER.createObjectNode();
        for (String protocol : values(result.path("supportedProtocols"))) {
            compatibilityByProtocol.set(protocol, compatibility(snapshot, result, protocol, null, null, null));
        }
        result.set("compatibilityByProtocol", compatibilityByProtocol);
        result.put("catalogVersion", snapshot.catalogVersion());
        result.put("catalogSource", snapshot.source());
        return result;
    }

    @Override
    public JsonNode preview(Long providerId, String modelId, String protocol) {
        requireProvider(providerId);
        TokenDanceCatalogSnapshot snapshot = catalogManager.current(true);
        JsonNode entry = requireSelection(snapshot, modelId, protocol);
        ObjectNode compatibility = compatibility(snapshot, entry, protocol, providerId, null, null);
        RightHandAiModel candidate = buildModel(snapshot, providerId, entry, protocol);
        RightHandAiModel existing = existing(candidate);
        ObjectNode result = MAPPER.createObjectNode();
        result.put("modelId", modelId);
        result.put("protocol", protocol);
        result.put("catalogVersion", snapshot.catalogVersion());
        result.set("compatibility", compatibility);
        result.put("localModelCode", candidate.getModelCode());
        result.set("capability", parse(candidate.getCapabilityJson()));
        result.set("billingRule", parse(candidate.getBillingRuleJson()));
        var pricing = compile(snapshot, entry, protocol);
        result.put("pricingComplete", pricing.complete());
        result.set("warnings", MAPPER.valueToTree(pricing.warnings()));
        var evidence = snapshot.capabilities().resolve(modelId, protocol);
        result.put("verificationStatus", evidence.verificationStatus());
        result.set("capabilityEvidence", MAPPER.valueToTree(pricingAwareEvidence(evidence, pricing.complete())));
        result.put("importAction", existing == null ? "CREATE_DISABLED" : "PRESERVE_EXISTING");
        if (existing != null) {
            result.put("existingModelId", existing.getId());
            if (existing.getConfigVersion() != null) result.put("configVersion", existing.getConfigVersion());
            var selected = protocolViews(existing, protocol);
            result.put("importAction", selected.isEmpty() ? "ADD_PROTOCOL" : "PRESERVE_EXISTING");
            result.put(
                    "capabilityChanged",
                    selected.stream()
                            .anyMatch(view -> !catalogComparableCapability(view.getCapabilityJson())
                                    .equals(catalogComparableCapability(candidate.getCapabilityJson()))));
            result.put(
                    "billingChanged",
                    selected.stream()
                            .anyMatch(view ->
                                    !parse(view.getBillingRuleJson()).equals(parse(candidate.getBillingRuleJson()))));
            result.put(
                    "canRepairEmptyPricing",
                    compatibility.path("importable").asBoolean(false)
                            && pricing.complete()
                            && selected.stream().anyMatch(view -> hasRepairableCatalogPricing(view, pricing.rule())));
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void repairEmptyPricing(Long providerId, String modelId, String protocol, Long configVersion) {
        requireProvider(providerId);
        TokenDanceCatalogSnapshot snapshot = catalogManager.current(true);
        if (TokenDanceCompatibilityPolicy.blockedReason(snapshot.bundle(), modelId) != null) {
            log.info("TokenDance 不兼容模型拒绝目录修复: modelId={}", modelId);
            throw new ServiceException("不兼容右手 AI禁止导入");
        }
        JsonNode entry = requireSelection(snapshot, modelId, protocol);
        RightHandAiModel candidate = buildModel(snapshot, providerId, entry, protocol);
        RightHandAiModel current = existing(candidate);
        if (current == null || !providerId.equals(current.getProviderId()) || !"0".equals(current.getDelFlag())) {
            log.info("TokenDance SKU 修复未找到模型: providerId={}, modelId={}, protocol={}", providerId, modelId, protocol);
            throw new ServiceException("模型不存在或已删除");
        }
        if (configVersion == null || !configVersion.equals(current.getConfigVersion())) {
            log.info(
                    "TokenDance SKU 修复版本冲突: modelCode={}, expected={}, actual={}",
                    current.getModelCode(),
                    configVersion,
                    current.getConfigVersion());
            throw new ServiceException("配置已更新请刷新");
        }
        var configured = modelDefinitions.definitions(current.getId());
        if (!configured.isEmpty()) {
            var pricing = compile(snapshot, entry, protocol);
            if (!pricing.complete()) throw new ServiceException("目录成本尚不完整");
            var selectedRoutes = configured.stream()
                    .flatMap(cap -> cap.getBindings().stream())
                    .filter(route -> ("tokendance:" + protocol).equals(route.getProtocol()))
                    .toList();
            if (selectedRoutes.isEmpty()) throw new ServiceException("模型尚未绑定此协议");
            boolean repaired = false;
            for (var route : selectedRoutes) {
                RightHandAiModel priced = new RightHandAiModel();
                priced.setCapabilityJson(com.alibaba.fastjson2.JSON.toJSONString(route.getCapability()));
                priced.setBillingMode(route.getBillingMode());
                priced.setBillingRuleJson(com.alibaba.fastjson2.JSON.toJSONString(route.getBillingRule()));
                if (!hasRepairableCatalogPricing(priced, pricing.rule())) continue;
                route.setBillingRule(com.alibaba.fastjson2.JSON.parseObject(
                        MAPPER.valueToTree(pricing.rule()).toString()));
                repaired = true;
            }
            if (!repaired) throw new ServiceException("已有价格不能覆盖");
            current.setCapabilities(configured);
            modelDefinitions.save(current, false);
            return;
        }
        JsonNode currentCapability = parse(current.getCapabilityJson());
        if (!modelId.equals(currentCapability.path("catalogModelId").asText())
                || !protocol.equals(currentCapability.path("catalogProtocol").asText())) {
            log.info(
                    "TokenDance SKU 修复目录绑定不匹配: modelCode={}, modelId={}, protocol={}",
                    current.getModelCode(),
                    modelId,
                    protocol);
            throw new ServiceException("目录绑定不匹配");
        }
        var pricing = compile(snapshot, entry, protocol);
        if (!hasRepairableCatalogPricing(current, pricing.rule())) {
            log.info("TokenDance SKU 修复拒绝覆盖已有价格: modelCode={}", current.getModelCode());
            throw new ServiceException("已有价格不能覆盖");
        }
        if (!pricing.complete()) {
            log.info(
                    "TokenDance SKU 修复成本不完整: modelId={}, protocol={}, warnings={}",
                    modelId,
                    protocol,
                    pricing.warnings());
            throw new ServiceException("目录成本不完整");
        }
        RightHandAiModel update = new RightHandAiModel();
        update.setId(current.getId());
        update.setModelCode(current.getModelCode());
        update.setConfigVersion(configVersion);
        update.setBillingMode("SKU");
        ObjectNode patch = MAPPER.valueToTree(pricing.rule());
        List<String> absent = new ArrayList<>();
        patch.fields().forEachRemaining(field -> {
            if (field.getValue().isNull()) absent.add(field.getKey());
        });
        patch.remove(absent);
        update.setBillingRuleJson(patch.toString());
        models.updateRightHandAiModel(update);
    }

    private boolean hasRepairableCatalogPricing(RightHandAiModel model, BillingRule catalogRule) {
        JsonNode billing = parse(model.getBillingRuleJson());
        JsonNode capability = parse(model.getCapabilityJson());
        JsonNode skus = billing.path("skus");
        boolean emptyOrDisabled = skus.isMissingNode()
                || skus.isNull()
                || (skus.isArray()
                        && (skus.isEmpty()
                                || java.util.stream.StreamSupport.stream(skus.spliterator(), false)
                                        .noneMatch(sku -> sku.path("enabled").asBoolean(false))));
        return "SKU".equals(model.getBillingMode())
                && capability.hasNonNull("catalogModelId")
                && capability.hasNonNull("catalogProtocol")
                && billing.isObject()
                && (emptyOrDisabled || isLegacyUnnumberedCatalogPricing(billing, catalogRule));
    }

    private boolean isLegacyUnnumberedCatalogPricing(JsonNode current, BillingRule catalogRule) {
        if (catalogRule == null || !current.isObject()) return false;
        JsonNode currentSkus = current.path("skus");
        JsonNode expected = MAPPER.valueToTree(catalogRule);
        JsonNode expectedSkus = expected.path("skus");
        if (!currentSkus.isArray()
                || currentSkus.isEmpty()
                || !expectedSkus.isArray()
                || currentSkus.size() != expectedSkus.size()) {
            return false;
        }
        for (JsonNode sku : currentSkus) {
            if (!sku.path("priority").isIntegralNumber() || sku.path("priority").intValue() != 0) {
                return false;
            }
        }
        ObjectNode normalizedCurrent = ((ObjectNode) current).deepCopy();
        ObjectNode normalizedExpected = ((ObjectNode) expected).deepCopy();
        normalizeSkuPriorities(normalizedCurrent);
        normalizeSkuPriorities(normalizedExpected);
        return normalizedCurrent.equals(normalizedExpected);
    }

    private void normalizeSkuPriorities(ObjectNode rule) {
        JsonNode skus = rule.path("skus");
        if (!skus.isArray()) return;
        for (JsonNode sku : skus) {
            if (sku instanceof ObjectNode object) object.put("priority", 0);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<ImportResult> importModels(Long providerId, String catalogVersion, List<Selection> selections) {
        requireProvider(providerId);
        TokenDanceCatalogSnapshot snapshot = catalogManager.current(true);
        if (StrUtil.isNotBlank(catalogVersion) && !Objects.equals(catalogVersion, snapshot.catalogVersion())) {
            throw new ServiceException("目录已更新请刷新");
        }
        if (selections == null || selections.isEmpty() || selections.size() > 200)
            throw new ServiceException("请选择有效模型");
        providers.getOne(
                Wrappers.<RightHandAiProvider>lambdaQuery()
                        .eq(RightHandAiProvider::getId, providerId)
                        .last("FOR UPDATE"),
                false);
        List<ImportResult> results = new ArrayList<>();
        for (Selection selection : selections) {
            if (selection == null) throw new ServiceException("模型选择无效");
            JsonNode entry = requireSelection(snapshot, selection.modelId(), selection.protocol());
            ObjectNode compatible = compatibility(snapshot, entry, selection.protocol(), providerId, null, null);
            if (!compatible.path("importable").asBoolean(false)) {
                log.info(
                        "TokenDance 目录导入被兼容门禁拒绝: modelId={}, protocol={}, status={}",
                        selection.modelId(),
                        selection.protocol(),
                        compatible.path("status").asText());
                throw new ServiceException("模型暂不可导入");
            }
            RightHandAiModel candidate = buildModel(snapshot, providerId, entry, selection.protocol());
            RightHandAiModel saved = existing(candidate);
            if (saved == null) {
                addProtocolDefinitions(candidate, null);
                saved = candidate;
                results.add(
                        new ImportResult(selection.modelId(), selection.protocol(), saved.getId(), "CREATED_DISABLED"));
            } else {
                if (!providerId.equals(saved.getProviderId())) throw new ServiceException("模型编码已被占用");
                boolean added = addProtocolDefinitions(candidate, saved);
                results.add(new ImportResult(
                        selection.modelId(),
                        selection.protocol(),
                        saved.getId(),
                        added ? "PROTOCOL_ADDED" : "UNCHANGED"));
            }
        }
        return results;
    }

    private RightHandAiModel buildModel(
            TokenDanceCatalogSnapshot snapshot, Long providerId, JsonNode entry, String protocol) {
        String id = entry.path("modelId").asText();
        RightHandAiModel model = new RightHandAiModel();
        model.setProviderId(providerId);
        model.setModelCode("td_" + providerId + "_" + (id.length() > 60 ? SecureUtil.sha256(id) : id));
        model.setRealModelCode(id);
        model.setModelName(entry.path("name").asText());
        model.setProtocol("tokendance:" + protocol);
        model.setApiSuffix(PATHS.get(protocol));
        List<String> outputs = values(entry.path("architecture").path("output_modalities"));
        String type = outputs.contains("video")
                ? "video"
                : outputs.contains("image") ? "image" : outputs.contains("audio") ? "audio" : "text";
        if (protocol.contains("tts") || protocol.contains("t2a") || protocol.contains("voice_clone")) type = "audio";
        model.setModelType(type);
        model.setGenerateMode(defaultGenerateMode(type, id, protocol));
        model.setStatus("1");
        model.setDelFlag("0");
        model.setPriority(0);
        model.setBillingMode("SKU");
        model.setBillingVersion(1);
        model.setBillingMultiplier(BigDecimal.ONE);
        model.setIsFree(false);
        List<String> inputs = values(entry.path("architecture").path("input_modalities"));
        model.setSupportsTextInput(inputs.contains("text"));
        model.setSupportsImageInput(inputs.contains("image"));
        var evidence = snapshot.capabilities().resolve(id, protocol);
        ObjectNode capability = evidence.capabilityTemplate().deepCopy();
        capability.put("requiresConfiguredBilling", true);
        if (!capability.has("supportsVideoInput")) capability.put("supportsVideoInput", inputs.contains("video"));
        if (!capability.has("supportsAudioInput")) capability.put("supportsAudioInput", inputs.contains("audio"));
        if (!capability.has("allowedInputs")) capability.set("allowedInputs", MAPPER.valueToTree(inputs));
        if (!capability.has("inputModalities"))
            capability.set(
                    "inputModalities",
                    MAPPER.valueToTree(inputs.stream()
                            .map(value -> value.toUpperCase(Locale.ROOT))
                            .toList()));
        if (!capability.has("outputModalities"))
            capability.set(
                    "outputModalities",
                    MAPPER.valueToTree(outputs.stream()
                            .map(value -> value.toUpperCase(Locale.ROOT))
                            .toList()));
        capability.put("catalogModelId", id);
        capability.put("catalogProtocol", protocol);
        capability.put("catalogSource", entry.path("sourceUrl").asText());
        capability.put("catalogFetchedAt", entry.path("fetchedAt").asText());
        capability.put("catalogVersion", snapshot.catalogVersion());
        capability.put("verificationStatus", evidence.verificationStatus());
        if (!capability.has("contextWindowTokens")
                && entry.path("contextLength").asLong() > 0)
            capability.put("contextWindowTokens", entry.path("contextLength").asLong());
        if (capability.has("supportsTextInput"))
            model.setSupportsTextInput(capability.path("supportsTextInput").asBoolean());
        if (capability.has("supportsImageInput"))
            model.setSupportsImageInput(capability.path("supportsImageInput").asBoolean());
        if (capability.has("supportsAspectRatio"))
            model.setSupportsAspectRatio(capability.path("supportsAspectRatio").asBoolean());
        if (capability.has("supportsSizePreset"))
            model.setSupportsSizePreset(capability.path("supportsSizePreset").asBoolean());
        if (capability.has("supportsDuration"))
            model.setSupportsDuration(capability.path("supportsDuration").asBoolean());
        if (capability.has("supportsFirstFrame"))
            model.setSupportsFirstFrame(capability.path("supportsFirstFrame").asBoolean());
        if (capability.has("supportsLastFrame"))
            model.setSupportsLastFrame(capability.path("supportsLastFrame").asBoolean());
        if (capability.has("supportsMultiImageInput"))
            model.setSupportsMultiImageInput(
                    capability.path("supportsMultiImageInput").asBoolean());
        if (capability.path("maxOutputCount").isIntegralNumber())
            model.setMaxOutputCount(capability.path("maxOutputCount").intValue());
        if (capability.hasNonNull("defaultSize"))
            model.setDefaultSizeCode(capability.path("defaultSize").asText());
        else if (capability.hasNonNull("defaultSizeCode"))
            model.setDefaultSizeCode(capability.path("defaultSizeCode").asText());
        if (capability.hasNonNull("defaultAspectRatio"))
            model.setDefaultAspectRatio(capability.path("defaultAspectRatio").asText());
        if (capability.path("defaultDurationSeconds").isIntegralNumber())
            model.setDefaultDurationSeconds(
                    capability.path("defaultDurationSeconds").intValue());
        applySceneSummary(model, capability);
        model.setCapabilityJson(capability.toString());
        TokenDanceCatalogPricingCompiler.Compilation pricing = compile(snapshot, entry, protocol);
        if (!pricing.complete()) pricing.rule().getSkus().forEach(sku -> sku.setEnabled(false));
        model.setBillingRuleJson(MAPPER.valueToTree(pricing.rule()).toString());
        model.setRemark("TokenDance 在线目录导入；请完成凭证与真实协议联调后启用。");
        return model;
    }

    private static String defaultGenerateMode(String type, String modelId, String protocol) {
        if ("image".equals(type)) return "text_to_image";
        if (!"video".equals(type)) return type;
        if (modelId.endsWith("-r2v")) return "reference_to_video";
        if (protocol.contains("image2video") || modelId.endsWith("-i2v")) return "image_to_video";
        return "text_to_video";
    }

    private static void applySceneSummary(RightHandAiModel model, ObjectNode capability) {
        JsonNode scenes = capability.path("sceneRules");
        if (!scenes.isObject()) return;
        boolean first = scenes.has("imageToVideo") || scenes.has("startEndToVideo");
        boolean last = scenes.has("startEndToVideo");
        if (!capability.has("supportsFirstFrame")) model.setSupportsFirstFrame(first);
        if (!capability.has("supportsLastFrame")) model.setSupportsLastFrame(last);
    }

    private RightHandAiModel existing(String modelCode) {
        return models.getOne(
                Wrappers.<RightHandAiModel>lambdaQuery()
                        .eq(RightHandAiModel::getModelCode, modelCode)
                        .eq(RightHandAiModel::getDelFlag, "0")
                        .last("limit 1"),
                false);
    }

    private RightHandAiModel existing(RightHandAiModel candidate) {
        List<RightHandAiModel> matches = models.list(Wrappers.<RightHandAiModel>lambdaQuery()
                .eq(RightHandAiModel::getProviderId, candidate.getProviderId())
                .eq(RightHandAiModel::getRealModelCode, candidate.getRealModelCode())
                .eq(RightHandAiModel::getDelFlag, "0"));
        if (matches.size() > 1) {
            log.info("目录模型有待合并记录: providerId={}, modelId={}", candidate.getProviderId(), candidate.getRealModelCode());
            throw new ServiceException("请先统一重复模型");
        }
        return matches.isEmpty() ? null : matches.get(0);
    }

    private boolean addProtocolDefinitions(RightHandAiModel candidate, RightHandAiModel saved) {
        var incoming =
                cn.tolim.righthand.application.core.model.definition.LegacyModelDefinitionConverter.convert(candidate);
        for (var definition : incoming)
            for (var route : definition.getBindings()) {
                route.setCode(
                        "protocol_" + SecureUtil.sha256(route.getProtocol()).substring(0, 16));
            }
        if (saved == null) {
            candidate.setCapabilities(incoming);
            modelDefinitions.save(candidate, true);
            return true;
        }
        List<cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition> configured =
                new ArrayList<>(modelDefinitions.definitions(saved.getId()));
        boolean materializeLegacyDefinition = configured.isEmpty();
        if (materializeLegacyDefinition)
            configured.addAll(
                    cn.tolim.righthand.application.core.model.definition.LegacyModelDefinitionConverter.convert(saved));
        boolean changed = false;
        for (var definition : incoming) {
            var current = configured.stream()
                    .filter(d -> Objects.equals(d.getCode(), definition.getCode()))
                    .findFirst()
                    .orElse(null);
            if (current == null) {
                definition.setDefaultCapability(false);
                definition.setEnabled(false);
                configured.add(definition);
                changed = true;
            } else {
                var routes = new ArrayList<>(current.getBindings());
                for (var route : definition.getBindings()) {
                    if (routes.stream().anyMatch(r -> Objects.equals(r.getProtocol(), route.getProtocol()))) continue;
                    route.setDefaultBinding(false);
                    route.setEnabled(false);
                    routes.add(route);
                    changed = true;
                }
                current.setBindings(routes);
            }
        }
        if (changed || materializeLegacyDefinition) {
            saved.setCapabilities(configured);
            modelDefinitions.save(saved, false);
        }
        return changed || materializeLegacyDefinition;
    }

    private TokenDanceCapabilityTemplateRegistry.Resolution pricingAwareEvidence(
            TokenDanceCapabilityTemplateRegistry.Resolution evidence, boolean pricingComplete) {
        if (!pricingComplete || !evidence.activationBlockers().contains("PRICING_COVERAGE_REQUIRED")) {
            return evidence;
        }
        List<String> blockers = evidence.activationBlockers().stream()
                .filter(blocker -> !"PRICING_COVERAGE_REQUIRED".equals(blocker))
                .toList();
        return new TokenDanceCapabilityTemplateRegistry.Resolution(
                evidence.modelId(),
                evidence.protocol(),
                evidence.evidenceStatus(),
                evidence.coverageStatus(),
                evidence.verificationStatus(),
                evidence.capabilityTemplate(),
                evidence.requirements(),
                evidence.evidence(),
                blockers,
                evidence.autoActivationAllowed());
    }

    private void requireProvider(Long providerId) {
        RightHandAiProvider provider = providerId == null ? null : providers.getById(providerId);
        if (provider == null
                || !"tokendance".equalsIgnoreCase(provider.getProviderCode())
                || !"0".equals(provider.getDelFlag())) {
            throw new ServiceException("供应商不匹配");
        }
    }

    private JsonNode requireSelection(TokenDanceCatalogSnapshot snapshot, String id, String protocol) {
        JsonNode entry = requireEntry(snapshot, id);
        if (!PATHS.containsKey(protocol == null ? "" : protocol)
                || !values(entry.path("supportedProtocols")).contains(protocol)) {
            throw new ServiceException("模型协议不支持");
        }
        return entry;
    }

    private JsonNode requireEntry(TokenDanceCatalogSnapshot snapshot, String id) {
        JsonNode entry = snapshot.entries().get(id);
        if (entry == null) throw new ServiceException("模型不在当前目录");
        return entry;
    }

    private TokenDanceCatalogPricingCompiler.Compilation compile(
            TokenDanceCatalogSnapshot snapshot, JsonNode entry, String protocol) {
        return TokenDanceCatalogPricingCompiler.compile(entry, protocol, snapshot.pricingContext());
    }

    private ObjectNode compatibility(
            TokenDanceCatalogSnapshot snapshot,
            JsonNode entry,
            String protocol,
            Long providerId,
            Boolean knownPricingComplete,
            Map<String, List<RightHandAiModel>> imported) {
        String modelId = entry.path("modelId").asText();
        String status = "IMPORTABLE";
        String reason = "可导入为停用模型";
        List<String> missingFeatures = snapshot.requiredFeatures(modelId, protocol).stream()
                .filter(feature -> !SUPPORTED_FEATURES.contains(feature))
                .toList();
        boolean pricingComplete = knownPricingComplete != null
                ? knownPricingComplete
                : compile(snapshot, entry, protocol).complete();
        String minimumVersion = snapshot.minimumAppVersion(modelId, protocol);
        String blockedReason = TokenDanceCompatibilityPolicy.blockedReason(snapshot.bundle(), modelId);
        if (blockedReason != null) {
            status = "RIGHT_HAND_INCOMPATIBLE";
            reason = blockedReason;
        } else if (snapshot.deprecated(modelId, protocol)) {
            status = "DEPRECATED";
            reason = "目录已标记停用";
        } else if (!VersionCompareUtil.isAtLeast(catalogManager.currentVersion(), minimumVersion)) {
            status = "UPGRADE_REQUIRED";
            reason = "需要升级到 " + minimumVersion;
        } else if (!PATHS.containsKey(protocol)) {
            status = "PROTOCOL_UNSUPPORTED";
            reason = "当前程序未实现该协议";
        } else if (snapshot.capabilityContractVersion(modelId, protocol) > catalogManager.supportedCapabilityContract()
                || !missingFeatures.isEmpty()) {
            status = "CAPABILITY_UNSUPPORTED";
            reason = "当前程序不支持这些能力";
        } else if (snapshot.billingContractVersion(modelId, protocol) > catalogManager.supportedBillingContract()
                || !pricingComplete) {
            status = "PRICING_INCOMPLETE";
            reason = "成本 SKU 尚未完整适配";
        } else if ("UNVERIFIED"
                .equals(snapshot.capabilities().resolve(modelId, protocol).verificationStatus())) {
            status = "CATALOG_UNVERIFIED";
            reason = "目录能力证据不足";
        }

        boolean importable = "IMPORTABLE".equals(status);
        boolean selectable = importable;
        if (importable && providerId != null) {
            RightHandAiModel candidate = buildModel(snapshot, providerId, entry, protocol);
            List<RightHandAiModel> matches = imported == null
                    ? models.list(Wrappers.<RightHandAiModel>lambdaQuery()
                            .eq(RightHandAiModel::getProviderId, providerId)
                            .eq(RightHandAiModel::getRealModelCode, candidate.getRealModelCode())
                            .eq(RightHandAiModel::getDelFlag, "0"))
                    : imported.getOrDefault(candidate.getRealModelCode(), List.of());
            var views = matches.size() == 1 ? protocolViews(matches.get(0), protocol) : List.<RightHandAiModel>of();
            if (matches.size() > 1) {
                status = "MIGRATION_REQUIRED";
                reason = "存在重复模型，请先预检并统一模型";
                importable = false;
                selectable = false;
            }
            if (!views.isEmpty()) {
                boolean changed = views.stream()
                        .anyMatch(current -> !catalogComparableCapability(current.getCapabilityJson())
                                        .equals(catalogComparableCapability(candidate.getCapabilityJson()))
                                || !parse(current.getBillingRuleJson()).equals(parse(candidate.getBillingRuleJson())));
                status = changed ? "UPDATE_AVAILABLE" : "IMPORTED";
                reason = changed ? "目录存在更新，现有配置不会自动覆盖" : "已经导入";
                selectable = false;
            }
        }
        ObjectNode result = MAPPER.createObjectNode();
        result.put("status", status);
        result.put("importable", importable);
        result.put("selectable", selectable);
        result.put("reason", reason);
        result.put("minimumAppVersion", minimumVersion);
        result.put("currentAppVersion", catalogManager.currentVersion());
        result.put("capabilityContractVersion", snapshot.capabilityContractVersion(modelId, protocol));
        result.put("billingContractVersion", snapshot.billingContractVersion(modelId, protocol));
        result.set("requiredFeatures", MAPPER.valueToTree(snapshot.requiredFeatures(modelId, protocol)));
        result.set("missingFeatures", MAPPER.valueToTree(missingFeatures));
        return result;
    }

    private List<RightHandAiModel> protocolViews(RightHandAiModel model, String protocol) {
        var configured = modelDefinitions.definitions(model.getId());
        if (configured.isEmpty())
            return ("tokendance:" + protocol).equals(model.getProtocol()) ? List.of(model) : List.of();
        var routes = configured.stream()
                .flatMap(cap -> cap.getBindings().stream())
                .filter(route -> ("tokendance:" + protocol).equals(route.getProtocol()))
                .toList();
        return routes.stream()
                .map(route -> {
                    RightHandAiModel view = new RightHandAiModel();
                    cn.hutool.core.bean.BeanUtil.copyProperties(model, view);
                    view.setCapabilityJson(com.alibaba.fastjson2.JSON.toJSONString(route.getCapability()));
                    view.setBillingMode(route.getBillingMode());
                    view.setBillingRuleJson(com.alibaba.fastjson2.JSON.toJSONString(route.getBillingRule()));
                    return view;
                })
                .toList();
    }

    @Override
    public JsonNode status() {
        return catalogManager.status();
    }

    @Override
    public JsonNode refresh() {
        catalogManager.refresh(true);
        return catalogManager.status();
    }

    private static Set<String> supportedFeatures() {
        LinkedHashSet<String> features = new LinkedHashSet<>();
        features.add("tokendance.catalog.v1");
        features.add("capability.contract.v1");
        features.add("billing.contract.v1");
        PATHS.keySet().forEach(protocol -> features.add("protocol:" + protocol));
        return Set.copyOf(features);
    }

    private static List<String> values(JsonNode array) {
        List<String> values = new ArrayList<>();
        if (array.isArray()) array.forEach(value -> values.add(value.asText()));
        return values;
    }

    private static JsonNode parse(String json) {
        if (StrUtil.isBlank(json)) return MAPPER.createObjectNode();
        try {
            return MAPPER.readTree(json);
        } catch (Exception ex) {
            throw new ServiceException("模型配置无效");
        }
    }

    private static JsonNode catalogComparableCapability(String json) {
        JsonNode parsed = parse(json);
        if (parsed instanceof ObjectNode object) {
            ObjectNode normalized = object.deepCopy();
            normalized.remove(List.of("catalogVersion", "catalogFetchedAt", "catalogSource"));
            return normalized;
        }
        return parsed;
    }
}
