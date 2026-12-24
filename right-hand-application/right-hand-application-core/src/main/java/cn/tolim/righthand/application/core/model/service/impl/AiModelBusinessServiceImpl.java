package cn.tolim.righthand.application.core.model.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.billing.service.IBillingDetailQueryService;
import cn.tolim.righthand.application.core.enums.CreationModeEnum;
import cn.tolim.righthand.application.core.enums.ProjectTypeEnum;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.application.core.model.definition.ModelClientParameterVisibility;
import cn.tolim.righthand.application.core.model.dto.AiModelListRequest;
import cn.tolim.righthand.application.core.model.service.IAiModelBusinessService;
import cn.tolim.righthand.application.core.model.util.BuiltInBrandIcons;
import cn.tolim.righthand.application.core.model.vo.AiModelFuncGroupVO;
import cn.tolim.righthand.application.core.model.vo.AiModelVO;
import cn.tolim.righthand.application.core.model.vo.CapabilityVO;
import cn.tolim.righthand.application.core.model.vo.ModelCapabilityOptionVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelFuncConfig;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelFuncConfigService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.support.ModelInputRequirementResolver;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class AiModelBusinessServiceImpl implements IAiModelBusinessService {
    private static final String STATUS_NORMAL = "0";
    private static final String DEL_FLAG_NORMAL = "0";

    private static final String FUNC_CODE_STORYBOARD_VIDEO = "main_storyboard_video";
    private static final String FUNC_CODE_STORYBOARD_VIDEO_MULTI_PRO = "main_storyboard_video_multi_pro";

    private static final String MODEL_TYPE_TEXT = "text";
    private static final String MODEL_TYPE_IMAGE = "image";
    private static final String MODEL_TYPE_VIDEO = "video";

    private final IRightHandAiModelService aiModelService;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.relay.OfficialRelayService officialRelay;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelDefinitionService modelDefinitions;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelBusinessBindingService modelBusinessBindings;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.media.provider.audio.OfficialAudioClientContract audioClientContract;

    private final IRightHandAiProviderService aiProviderService;
    private final IRightHandAiModelFuncConfigService aiModelFuncConfigService;
    private final IBillingDetailQueryService billingDetailQueryService;
    private final IRightHandComicProjectService rightHandComicProjectService;
    private final IRightHandComicEpisodeService rightHandComicEpisodeService;

    public AiModelBusinessServiceImpl(
            IRightHandAiModelService aiModelService,
            IRightHandAiProviderService aiProviderService,
            IRightHandAiModelFuncConfigService aiModelFuncConfigService,
            IBillingDetailQueryService billingDetailQueryService,
            IRightHandComicProjectService rightHandComicProjectService,
            IRightHandComicEpisodeService rightHandComicEpisodeService) {
        this.aiModelService = aiModelService;
        this.aiProviderService = aiProviderService;
        this.aiModelFuncConfigService = aiModelFuncConfigService;
        this.billingDetailQueryService = billingDetailQueryService;
        this.rightHandComicProjectService = rightHandComicProjectService;
        this.rightHandComicEpisodeService = rightHandComicEpisodeService;
    }

    @Override
    public List<AiModelVO> listAvailableModels(String modelType) {
        AiModelListRequest req = new AiModelListRequest();
        req.setModelType(modelType);
        return listAvailableModels(req);
    }

    @Override
    public List<AiModelVO> listAvailableModels(AiModelListRequest request) {
        return listAvailableModelsInScope(request, null);
    }

    @Override
    public List<AiModelVO> listAvailableModelsByCodes(AiModelListRequest request, List<String> modelCodes) {
        if (modelCodes == null || modelCodes.isEmpty()) return List.of();
        List<String> codes = modelCodes.stream()
                .filter(StrUtil::isNotBlank)
                .map(String::trim)
                .distinct()
                .toList();
        if (codes.isEmpty()) return List.of();
        if (codes.size() > 200)
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.model.service.impl.ai_model_business_service_impl.1"));
        return listAvailableModelsInScope(request, codes);
    }

    private List<AiModelVO> listAvailableModelsInScope(AiModelListRequest request, List<String> modelCodes) {
        String modelType = Objects.isNull(request) ? null : request.getModelType();
        String generateMode = Objects.isNull(request) ? null : request.getGenerateMode();
        LambdaQueryWrapper<RightHandAiModel> modelWrapper = Wrappers.lambdaQuery();
        modelWrapper.select(
                RightHandAiModel::getId,
                RightHandAiModel::getModelCode,
                RightHandAiModel::getRealModelCode,
                RightHandAiModel::getProtocol,
                RightHandAiModel::getHeartRouteKey,
                RightHandAiModel::getModelName,
                RightHandAiModel::getLogoUrl,
                RightHandAiModel::getModelType,
                RightHandAiModel::getGenerateMode,
                RightHandAiModel::getCostCredits,
                RightHandAiModel::getPriority,
                RightHandAiModel::getProviderId,
                RightHandAiModel::getStatus,
                RightHandAiModel::getDelFlag,
                RightHandAiModel::getBillingMode,
                RightHandAiModel::getBillingRuleJson,
                RightHandAiModel::getBillingMultiplier,
                RightHandAiModel::getIsFree,
                RightHandAiModel::getRemark);
        modelWrapper.eq(RightHandAiModel::getStatus, STATUS_NORMAL);
        modelWrapper.eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL);
        if (StrUtil.isNotBlank(modelType)) {
            modelWrapper.eq(RightHandAiModel::getModelType, modelType);
        }
        modelWrapper.in(modelCodes != null, RightHandAiModel::getModelCode, modelCodes);
        modelWrapper.orderByDesc(RightHandAiModel::getPriority);
        List<RightHandAiModel> models = aiModelService.list(modelWrapper);
        if (CollectionUtil.isEmpty(models)) return List.of();
        models = models.stream().filter(model -> model.getProviderId() != null).toList();
        if (models.isEmpty()) return List.of();
        LambdaQueryWrapper<RightHandAiProvider> providerWrapper = Wrappers.lambdaQuery();
        providerWrapper.select(
                RightHandAiProvider::getId,
                RightHandAiProvider::getProviderCode,
                RightHandAiProvider::getProviderName,
                RightHandAiProvider::getLogoUrl,
                RightHandAiProvider::getStatus,
                RightHandAiProvider::getDelFlag,
                RightHandAiProvider::getProviderCategory);
        providerWrapper.in(
                RightHandAiProvider::getId,
                models.stream()
                        .map(RightHandAiModel::getProviderId)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList());
        providerWrapper.eq(RightHandAiProvider::getDelFlag, DEL_FLAG_NORMAL);
        List<RightHandAiProvider> providers = aiProviderService.list(providerWrapper);

        Set<Long> relayModelIds = officialRelay == null ? Set.of() : officialRelay.eligibleIds(models, providers);
        Set<Long> availableProviderIds = providers.stream()
                .filter(provider -> STATUS_NORMAL.equals(provider.getStatus())
                        && !cn.tolim.righthand.application.core.relay.OfficialRelayService.CODE.equals(
                                provider.getProviderCode()))
                .map(RightHandAiProvider::getId)
                .collect(Collectors.toSet());
        Map<Long, String> providerNameMap = providers.stream()
                .collect(Collectors.toMap(RightHandAiProvider::getId, RightHandAiProvider::getProviderName));
        Map<Long, String> providerCodeMap = providers.stream()
                .collect(Collectors.toMap(RightHandAiProvider::getId, RightHandAiProvider::getProviderCode));
        Map<Long, String> providerLogoMap = providers.stream()
                .filter(p -> BuiltInBrandIcons.resolve(p.getProviderCode(), p.getLogoUrl()) != null)
                .collect(Collectors.toMap(
                        RightHandAiProvider::getId,
                        p -> BuiltInBrandIcons.resolve(p.getProviderCode(), p.getLogoUrl())));

        if (availableProviderIds.isEmpty() && relayModelIds.isEmpty()) {
            log.info(Messages.get("log.application_core.model.service.impl.ai_model_business_service_impl.1"));
            return new ArrayList<>();
        }

        models = models.stream()
                .filter(model ->
                        availableProviderIds.contains(model.getProviderId()) || relayModelIds.contains(model.getId()))
                .toList();
        modelDefinitions.preload(models);

        if (CollectionUtil.isEmpty(models)) {
            log.info(Messages.get(
                    "log.application_core.model.service.impl.ai_model_business_service_impl.2",
                    modelType,
                    generateMode));
            return new ArrayList<>();
        }

        BigDecimal globalFactor = billingDetailQueryService.readGlobalPriceFactor();
        List<AiModelVO> result = new ArrayList<>();
        for (RightHandAiModel model : models) {
            RightHandAiModel projected = modelDefinitions.project(model, generateMode);
            if (projected == null) continue;
            String providerName = providerNameMap.get(model.getProviderId());
            String providerLogo = providerLogoMap.get(model.getProviderId());
            AiModelVO item = buildModelVo(
                    projected, providerCodeMap.get(model.getProviderId()), providerName, providerLogo, globalFactor);
            List<ModelCapabilityOptionVO> options = new ArrayList<>();
            for (var capability : model.getCapabilities()) {
                if (!Boolean.TRUE.equals(capability.getEnabled())
                        || (StrUtil.isNotBlank(generateMode)
                                && !Objects.equals(capability.getCode(), projected.getSelectedCapabilityCode())))
                    continue;
                ModelCapabilityOptionVO option =
                        buildCapabilityOption(model, capability, null, providerName, providerLogo, globalFactor);
                if (option != null) options.add(option);
            }
            item.setAvailableCapabilities(options);
            result.add(item);
        }

        log.info(Messages.get(
                "log.application_core.model.service.impl.ai_model_business_service_impl.3",
                modelType,
                generateMode,
                result.size()));
        return result;
    }

    @Override
    public List<AiModelVO> listAvailableModelsByFuncCode(String funcCode) {
        if (StrUtil.isBlank(funcCode)) {
            log.info(Messages.get("log.application_core.model.service.impl.ai_model_business_service_impl.4"));
            return new ArrayList<>();
        }

        RightHandAiModelFuncConfig funcConfig = queryEnabledFuncConfig(funcCode);
        if (Objects.isNull(funcConfig)) {
            log.info(
                    Messages.get("log.application_core.model.service.impl.ai_model_business_service_impl.5", funcCode));
            return new ArrayList<>();
        }

        List<AiModelVO> result = resolveModelsByFuncConfig(funcConfig);
        log.info(Messages.get(
                "log.application_core.model.service.impl.ai_model_business_service_impl.6", funcCode, result.size()));
        return result;
    }

    private RightHandAiModelFuncConfig queryEnabledFuncConfig(String funcCode) {
        LambdaQueryWrapper<RightHandAiModelFuncConfig> funcWrapper = Wrappers.lambdaQuery();
        funcWrapper.select(
                RightHandAiModelFuncConfig::getId,
                RightHandAiModelFuncConfig::getFuncCode,
                RightHandAiModelFuncConfig::getFuncName,
                RightHandAiModelFuncConfig::getModelType,
                RightHandAiModelFuncConfig::getGenerateMode,
                RightHandAiModelFuncConfig::getModelIds,
                RightHandAiModelFuncConfig::getStatus,
                RightHandAiModelFuncConfig::getDelFlag);
        funcWrapper.eq(RightHandAiModelFuncConfig::getFuncCode, funcCode);
        funcWrapper.eq(RightHandAiModelFuncConfig::getStatus, STATUS_NORMAL);
        funcWrapper.eq(RightHandAiModelFuncConfig::getDelFlag, DEL_FLAG_NORMAL);
        return aiModelFuncConfigService.getOne(funcWrapper, false);
    }

    private List<AiModelVO> resolveModelsByFuncConfig(RightHandAiModelFuncConfig funcConfig) {
        String funcCode = funcConfig.getFuncCode();

        List<Long> orderedModelIds = parseModelIdsJson(funcConfig.getModelIds(), funcCode);
        if (CollectionUtil.isEmpty(orderedModelIds)) {
            log.info(
                    Messages.get("log.application_core.model.service.impl.ai_model_business_service_impl.7", funcCode));
            return new ArrayList<>();
        }

        LambdaQueryWrapper<RightHandAiModel> modelWrapper = Wrappers.lambdaQuery();
        modelWrapper.select(
                RightHandAiModel::getId,
                RightHandAiModel::getModelCode,
                RightHandAiModel::getRealModelCode,
                RightHandAiModel::getProtocol,
                RightHandAiModel::getHeartRouteKey,
                RightHandAiModel::getModelName,
                RightHandAiModel::getLogoUrl,
                RightHandAiModel::getModelType,
                RightHandAiModel::getGenerateMode,
                RightHandAiModel::getCostCredits,
                RightHandAiModel::getPriority,
                RightHandAiModel::getProviderId,
                RightHandAiModel::getStatus,
                RightHandAiModel::getDelFlag,
                RightHandAiModel::getBillingMode,
                RightHandAiModel::getBillingRuleJson,
                RightHandAiModel::getBillingMultiplier,
                RightHandAiModel::getIsFree,
                RightHandAiModel::getRemark);
        modelWrapper.in(RightHandAiModel::getId, orderedModelIds);
        modelWrapper.eq(RightHandAiModel::getStatus, STATUS_NORMAL);
        modelWrapper.eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL);
        List<RightHandAiModel> models = aiModelService.list(modelWrapper);
        modelDefinitions.preload(models);
        if (CollectionUtil.isEmpty(models)) {
            log.info(Messages.get(
                    "log.application_core.model.service.impl.ai_model_business_service_impl.8",
                    funcCode,
                    orderedModelIds));
            return new ArrayList<>();
        }

        LambdaQueryWrapper<RightHandAiProvider> providerWrapper = Wrappers.lambdaQuery();
        providerWrapper.select(
                RightHandAiProvider::getId,
                RightHandAiProvider::getProviderCode,
                RightHandAiProvider::getProviderName,
                RightHandAiProvider::getLogoUrl,
                RightHandAiProvider::getStatus,
                RightHandAiProvider::getDelFlag,
                RightHandAiProvider::getProviderCategory);
        providerWrapper.eq(RightHandAiProvider::getDelFlag, DEL_FLAG_NORMAL);
        List<RightHandAiProvider> providers = aiProviderService.list(providerWrapper);
        Set<Long> relayModelIds = officialRelay == null ? Set.of() : officialRelay.eligibleIds(models, providers);
        Set<Long> availableProviderIds = providers.stream()
                .filter(provider -> STATUS_NORMAL.equals(provider.getStatus())
                        && !cn.tolim.righthand.application.core.relay.OfficialRelayService.CODE.equals(
                                provider.getProviderCode()))
                .map(RightHandAiProvider::getId)
                .collect(Collectors.toSet());
        Map<Long, String> providerNameMap = providers.stream()
                .collect(Collectors.toMap(RightHandAiProvider::getId, RightHandAiProvider::getProviderName));
        Map<Long, String> providerCodeMap = providers.stream()
                .collect(Collectors.toMap(RightHandAiProvider::getId, RightHandAiProvider::getProviderCode));
        Map<Long, String> providerLogoMap = providers.stream()
                .filter(p -> BuiltInBrandIcons.resolve(p.getProviderCode(), p.getLogoUrl()) != null)
                .collect(Collectors.toMap(
                        RightHandAiProvider::getId,
                        p -> BuiltInBrandIcons.resolve(p.getProviderCode(), p.getLogoUrl())));

        Map<Long, RightHandAiModel> modelById = new LinkedHashMap<>();
        for (RightHandAiModel m : models) {
            modelById.put(m.getId(), m);
        }
        BigDecimal globalFactor = billingDetailQueryService.readGlobalPriceFactor();
        List<AiModelVO> result = new ArrayList<>();
        var businessBindings = modelBusinessBindings.forFunction(funcCode);
        Set<Long> structuredModelIds = modelDefinitions.structuredModelIds(orderedModelIds);
        for (Long id : orderedModelIds) {
            RightHandAiModel model = modelById.get(id);
            if (Objects.isNull(model)) {
                continue;
            }
            if (!availableProviderIds.contains(model.getProviderId()) && !relayModelIds.contains(model.getId())) {
                continue;
            }
            var defaults = businessBindings.stream()
                    .filter(binding -> Objects.equals(binding.getModelId(), model.getId())
                            && Boolean.TRUE.equals(binding.getDefaultCapability()))
                    .toList();
            if (structuredModelIds.contains(model.getId()) && defaults.size() != 1) continue;
            String selectedCapability = defaults.isEmpty()
                    ? funcConfig.getGenerateMode()
                    : defaults.get(0).getCapabilityCode();
            RightHandAiModel projected = model.getCapabilities().isEmpty()
                    ? model
                    : modelDefinitions.project(
                            model,
                            selectedCapability,
                            defaults.isEmpty() ? null : defaults.get(0).getDefaultsJson());
            if (projected == null) continue;
            if (Objects.equals(FUNC_CODE_STORYBOARD_VIDEO, funcCode)
                    && Objects.equals("dmc-h3-video", projected.getProtocol())
                    && Objects.equals("text_to_video", selectedCapability)) {
                var referenceBinding = businessBindings.stream()
                        .filter(binding -> Objects.equals(binding.getModelId(), model.getId())
                                && Objects.equals("reference_to_video", binding.getCapabilityCode()))
                        .findFirst();
                if (referenceBinding.isPresent()) {
                    RightHandAiModel referenceView = modelDefinitions.project(
                            model, "reference_to_video", referenceBinding.get().getDefaultsJson());
                    if (referenceView != null) projected = referenceView;
                }
            }
            AiModelVO item = buildModelVo(
                    projected,
                    providerCodeMap.get(model.getProviderId()),
                    providerNameMap.get(model.getProviderId()),
                    providerLogoMap.get(model.getProviderId()),
                    globalFactor);
            Set<String> boundCapabilityCodes = businessBindings.stream()
                    .filter(binding -> Objects.equals(binding.getModelId(), model.getId()))
                    .map(
                            cn.tolim.righthand.application.core.platform.domain.RightHandAiBusinessModelBinding
                                    ::getCapabilityCode)
                    .filter(StrUtil::isNotBlank)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            if (boundCapabilityCodes.isEmpty() && StrUtil.isNotBlank(selectedCapability)) {
                boundCapabilityCodes.add(selectedCapability);
            }
            if (model.getCapabilities() != null) {
                List<ModelCapabilityOptionVO> capabilityOptions = new ArrayList<>();
                for (var capability : model.getCapabilities()) {
                    if (!Boolean.TRUE.equals(capability.getEnabled())
                            || !boundCapabilityCodes.contains(capability.getCode())) {
                        continue;
                    }
                    var binding = businessBindings.stream()
                            .filter(value -> Objects.equals(value.getModelId(), model.getId())
                                    && Objects.equals(value.getCapabilityCode(), capability.getCode()))
                            .findFirst();
                    ModelCapabilityOptionVO option = buildCapabilityOption(
                            model,
                            capability,
                            binding.map(
                                            cn.tolim.righthand.application.core.platform.domain
                                                            .RightHandAiBusinessModelBinding::getDefaultsJson)
                                    .orElse(null),
                            providerNameMap.get(model.getProviderId()),
                            providerLogoMap.get(model.getProviderId()),
                            globalFactor);
                    if (option != null) capabilityOptions.add(option);
                }
                item.setAvailableCapabilities(capabilityOptions);
                if ("canvas.audio.generate".equals(funcCode) && capabilityOptions.isEmpty()) continue;
            }
            result.add(item);
        }
        return result;
    }

    private ModelCapabilityOptionVO buildCapabilityOption(
            RightHandAiModel model,
            ModelCapabilityDefinition capability,
            String businessDefaults,
            String providerName,
            String providerLogo,
            BigDecimal globalFactor) {
        RightHandAiModel projection = modelDefinitions.project(model, capability.getCode(), businessDefaults);
        if (projection == null) return null;
        ModelCapabilityDefinition effective = projection.getCapabilities().stream()
                .filter(value -> Objects.equals(value.getCode(), capability.getCode()))
                .findFirst()
                .orElse(capability);
        ModelCapabilityOptionVO option = new ModelCapabilityOptionVO();
        var runtimeMusicInputs = cn.tolim.righthand.application.core.media.service.MusicInputContract.inputSupport(
                projection.getProtocol(), projection.getCapabilityJson());
        option.setRuntimeMusicSupported(!runtimeMusicInputs.isEmpty());
        option.setRuntimeMusicInputSupport(runtimeMusicInputs);
        option.setAudio(audioClientContract.describe(projection));
        option.setCode(effective.getCode());
        option.setLabel(presentCapabilityLabel(effective));
        option.setGenerateMode(effective.getGenerateMode());
        ModelClientParameterVisibility.Result clientParameters = ModelClientParameterVisibility.sanitize(
                effective.getParameters(), model.getModelType(), effective.getGenerateMode());
        option.setParameterSchema(clientParameters.parameters());
        option.setParameterRules(effective.getRules());
        Map<String, Object> presentation = clientCapabilityPresentation(effective.getPresentation());
        if (!clientParameters.hiddenUnsupported().isEmpty()) {
            presentation = presentation == null ? new LinkedHashMap<>() : new LinkedHashMap<>(presentation);
            presentation.put("hiddenUnsupportedParameters", clientParameters.hiddenUnsupported());
        }
        option.setPresentation(presentation);
        option.setBilling(billingDetailQueryService.buildModelBillingDetail(
                projection, providerName, providerLogo, globalFactor));
        if (option.getAudio() != null && !audioBillingConfigured(option.getBilling())) return null;
        return option;
    }

    /**
     * User-facing capability names: Heart keeps provider route labels in English, while the
     * user catalog presents the official image generation modes with readable Chinese names.
     * The capability code and the admin read-back contract stay untouched.
     */
    static String presentCapabilityLabel(ModelCapabilityDefinition capability) {
        if (capability == null) return null;
        String label = capability.getLabel();
        if (label == null || !label.startsWith("Image API:")) return label;
        String generateMode =
                StrUtil.blankToDefault(capability.getGenerateMode(), "").trim();
        if ("text_to_image".equals(generateMode)) return "文生图";
        if ("image_to_image".equals(generateMode)) return "图生图";
        return label;
    }

    private boolean audioBillingConfigured(
            cn.tolim.righthand.application.core.billing.vo.ModelBillingDetailVO billing) {
        if (billing == null) return false;
        if (Boolean.TRUE.equals(billing.getIsFree())) return true;
        if (StrUtil.isNotBlank(billing.getPriceCurrency())
                && !"CNY".equalsIgnoreCase(billing.getPriceCurrency().trim())) return false;
        return billing.getRules() != null && !billing.getRules().isEmpty();
    }

    static Map<String, Object> clientCapabilityPresentation(Map<String, Object> source) {
        if (source == null || source.isEmpty()) return null;
        // Heart presentation is client-facing capability metadata. Keep every declared key
        // (including supportsTextInput/maxOutputCount/maxReferenceImages) so the user list
        // reflects the same capability declaration that the admin projection reads back.
        return new LinkedHashMap<>(source);
    }

    private AiModelVO buildModelVo(
            RightHandAiModel model,
            String providerCode,
            String providerName,
            String providerLogo,
            BigDecimal globalFactor) {
        AiModelVO vo = new AiModelVO();
        vo.setAudio(audioClientContract.describe(model));
        var runtimeMusicInputs = cn.tolim.righthand.application.core.media.service.MusicInputContract.inputSupport(
                model.getProtocol(), model.getCapabilityJson());
        vo.setRuntimeMusicSupported(!runtimeMusicInputs.isEmpty());
        vo.setRuntimeMusicInputSupport(runtimeMusicInputs);
        vo.setId(model.getId());
        vo.setModelCode(model.getModelCode());
        var legacy = model.getLegacyAliases() == null
                ? modelDefinitions.aliasesForModel(model.getId())
                : model.getLegacyAliases();
        vo.setLegacyModelCodes(legacy.stream()
                .map(cn.tolim.righthand.application.core.platform.domain.RightHandAiModelAlias::getLegacyModelCode)
                .toList());
        vo.setLegacyModelIds(legacy.stream()
                .map(cn.tolim.righthand.application.core.platform.domain.RightHandAiModelAlias::getLegacyModelId)
                .toList());
        vo.setCapabilityCode(model.getSelectedCapabilityCode());
        if (model.getCapabilities() != null)
            model.getCapabilities().stream()
                    .filter(d -> Objects.equals(d.getCode(), model.getSelectedCapabilityCode()))
                    .findFirst()
                    .ifPresent(d -> {
                        vo.setParameterSchema(ModelClientParameterVisibility.sanitize(
                                        d.getParameters(), model.getModelType(), d.getGenerateMode())
                                .parameters());
                        vo.setParameterRules(d.getRules());
                    });
        vo.setModelName(model.getModelName());
        vo.setDescription(model.getRemark());
        vo.setModelType(model.getModelType());
        vo.setGenerateMode(model.getGenerateMode());
        vo.setCostCredits(billingDetailQueryService.displayCostCredits(model, globalFactor));
        vo.setIsFree(Boolean.TRUE.equals(model.getIsFree()));
        vo.setPriority(model.getPriority());
        vo.setImageRefine(model.getImageRefine());
        vo.setProviderCode(providerCode);
        vo.setProviderName(providerName);
        vo.setModelLogo(model.getLogoUrl());
        vo.setProviderLogo(StrUtil.isNotBlank(model.getLogoUrl()) ? model.getLogoUrl() : providerLogo);
        vo.setSupportsTextInput(model.getSupportsTextInput());
        vo.setSupportsImageInput(model.getSupportsImageInput());
        vo.setSupportsMultiImageInput(model.getSupportsMultiImageInput());
        vo.setMaxOutputCount(model.getMaxOutputCount());
        vo.setDefaultOutputCount(model.getDefaultOutputCount());
        vo.setSupportsAspectRatio(model.getSupportsAspectRatio());
        vo.setSupportsSizePreset(model.getSupportsSizePreset());
        vo.setSupportsDuration(model.getSupportsDuration());
        vo.setSupportsFirstFrame(model.getSupportsFirstFrame());
        vo.setSupportsLastFrame(model.getSupportsLastFrame());
        vo.setDefaultSizeCode(model.getDefaultSizeCode());
        vo.setDefaultAspectRatio(model.getDefaultAspectRatio());
        vo.setDefaultDurationSeconds(model.getDefaultDurationSeconds());
        vo.setCapability(parseOrDefaultCapability(model.getModelType(), model.getCapabilityJson()));
        if (vo.getParameterSchema() != null
                && vo.getCapability() != null
                && vo.getParameterSchema().stream()
                        .anyMatch(p -> "audio".equals(p.getName())
                                || "generate_audio".equals(p.getName())
                                || "generate_audio_switch".equals(p.getName()))) {
            vo.getCapability().setSupportsAudio(Boolean.TRUE);
        }
        vo.setMaxPromptCharacters(vo.getCapability().getMaxPromptCharacters());
        vo.setMaxPromptCharactersCjk(vo.getCapability().getMaxPromptCharactersCjk());
        applyCapabilityDefaults(vo);
        vo.setMaxReferenceImages(
                ReferenceImageLimiter.resolveDisplayMax(model.getModelType(), model.getCapabilityJson()));
        vo.setMinReferenceImages(ReferenceImageLimiter.readMinFromCapabilityJson(model.getCapabilityJson()));
        vo.setInputRequirement(ModelInputRequirementResolver.resolve(
                model.getModelType(), model.getGenerateMode(),
                model.getCapabilityJson(), model.getSupportsImageInput()));
        normalizeCapabilityForDisplay(vo);
        vo.setBilling(
                billingDetailQueryService.buildModelBillingDetail(model, providerName, providerLogo, globalFactor));
        return vo;
    }

    private void normalizeCapabilityForDisplay(AiModelVO vo) {
        CapabilityVO cap = vo.getCapability();
        if (Objects.isNull(cap)) {
            return;
        }
        String type = vo.getModelType();
        boolean isImage = Objects.equals(MODEL_TYPE_IMAGE, type);
        boolean isVideo = Objects.equals(MODEL_TYPE_VIDEO, type);
        if (!isImage && !isVideo) {
            return;
        }
        if (Objects.isNull(cap.getSizeOptions())) {
            cap.setSizeOptions(new ArrayList<>());
        }
        if (Objects.isNull(cap.getAspectRatioOptions())) {
            cap.setAspectRatioOptions(new ArrayList<>());
        }
        if (CollectionUtil.isEmpty(cap.getSizeOptions())) {
            if (StrUtil.isBlank(cap.getDefaultSize())) {
                cap.setDefaultSize(vo.getDefaultSizeCode());
            }
        } else {
            String defaultSize =
                    resolveSupportedOption(cap.getSizeOptions(), cap.getDefaultSize(), vo.getDefaultSizeCode());
            cap.setDefaultSize(defaultSize);
            vo.setDefaultSizeCode(defaultSize);
        }
        if (CollectionUtil.isEmpty(cap.getAspectRatioOptions())) {
            if (StrUtil.isBlank(cap.getDefaultAspectRatio())) {
                cap.setDefaultAspectRatio(vo.getDefaultAspectRatio());
            }
        } else {
            String defaultAspectRatio = resolveSupportedOption(
                    cap.getAspectRatioOptions(), cap.getDefaultAspectRatio(), vo.getDefaultAspectRatio());
            cap.setDefaultAspectRatio(defaultAspectRatio);
            vo.setDefaultAspectRatio(defaultAspectRatio);
        }
        if (Objects.isNull(cap.getMaxReferenceImages())) {
            cap.setMaxReferenceImages(vo.getMaxReferenceImages());
        }
        if (Objects.isNull(cap.getMinReferenceImages())) {
            cap.setMinReferenceImages(vo.getMinReferenceImages());
        }
        if (isVideo) {
            if (CollectionUtil.isEmpty(cap.getDurationOptions())) {
                List<Integer> single = new ArrayList<>();
                Integer defaultDuration = Objects.nonNull(cap.getDefaultDurationSeconds())
                        ? cap.getDefaultDurationSeconds()
                        : vo.getDefaultDurationSeconds();
                if (Objects.nonNull(defaultDuration)) {
                    single.add(defaultDuration);
                }
                cap.setDurationOptions(single);
                cap.setDefaultDurationSeconds(defaultDuration);
                vo.setDefaultDurationSeconds(defaultDuration);
            } else {
                Integer defaultDuration = resolveSupportedDuration(
                        cap.getDurationOptions(), cap.getDefaultDurationSeconds(), vo.getDefaultDurationSeconds());
                cap.setDefaultDurationSeconds(defaultDuration);
                vo.setDefaultDurationSeconds(defaultDuration);
            }
            if (Objects.isNull(cap.getSupportsAudio())) {
                cap.setSupportsAudio(Boolean.FALSE);
            }
            if (Objects.isNull(cap.getSupportsReferenceAudio())) {
                cap.setSupportsReferenceAudio(Boolean.FALSE);
            }
            if (Objects.isNull(cap.getMaxReferenceAudios())) {
                cap.setMaxReferenceAudios(0);
            }
            if (Objects.isNull(cap.getReferenceAudioMinDurationSeconds())) {
                cap.setReferenceAudioMinDurationSeconds(java.math.BigDecimal.ZERO);
            }
            if (Objects.isNull(cap.getReferenceAudioMaxDurationSeconds())) {
                cap.setReferenceAudioMaxDurationSeconds(java.math.BigDecimal.ZERO);
            }
            if (Objects.isNull(cap.getReferenceAudioMaxTotalDurationSeconds())) {
                cap.setReferenceAudioMaxTotalDurationSeconds(java.math.BigDecimal.ZERO);
            }
            if (Objects.isNull(cap.getReferenceAudioFormats())) {
                cap.setReferenceAudioFormats(new ArrayList<>());
            }
            boolean defaultAudio =
                    Boolean.TRUE.equals(cap.getSupportsAudio()) && !Boolean.FALSE.equals(cap.getDefaultAudio());
            cap.setDefaultAudio(defaultAudio);
            cap.setDefaultGenerateAudio(defaultAudio);
            if (Objects.isNull(cap.getSupportsBgm())) {
                cap.setSupportsBgm(Boolean.FALSE);
            }
            if (Objects.isNull(cap.getSupportsVoiceId())) {
                cap.setSupportsVoiceId(Boolean.FALSE);
            }
            if (Objects.isNull(cap.getAudioTypes())) {
                cap.setAudioTypes(new ArrayList<>());
            }
        }
    }

    private String resolveSupportedOption(List<String> options, String capabilityDefault, String modelDefault) {
        String matched = ModelCapabilityResolver.matchOption(options, capabilityDefault);
        if (StrUtil.isNotBlank(matched)) {
            return matched;
        }
        matched = ModelCapabilityResolver.matchOption(options, modelDefault);
        if (StrUtil.isNotBlank(matched)) {
            return matched;
        }
        return options.stream()
                .filter(StrUtil::isNotBlank)
                .map(String::trim)
                .findFirst()
                .orElse(null);
    }

    private Integer resolveSupportedDuration(List<Integer> options, Integer capabilityDefault, Integer modelDefault) {
        if (Objects.nonNull(capabilityDefault) && options.contains(capabilityDefault)) {
            return capabilityDefault;
        }
        if (Objects.nonNull(modelDefault) && options.contains(modelDefault)) {
            return modelDefault;
        }
        return options.stream().filter(Objects::nonNull).findFirst().orElse(null);
    }

    @Override
    public List<AiModelVO> listAvailableModelsByFuncCodes(List<String> funcCodes) {
        if (CollectionUtil.isEmpty(funcCodes)) {
            log.info(Messages.get("log.application_core.model.service.impl.ai_model_business_service_impl.9"));
            return new ArrayList<>();
        }

        Map<Long, AiModelVO> mergedById = new LinkedHashMap<>();
        for (String funcCode : funcCodes) {
            if (StrUtil.isBlank(funcCode)) {
                continue;
            }
            List<AiModelVO> pool = listAvailableModelsByFuncCode(funcCode);
            for (AiModelVO vo : pool) {
                if (Objects.nonNull(vo) && Objects.nonNull(vo.getId())) {
                    mergedById.putIfAbsent(vo.getId(), vo);
                }
            }
        }

        List<AiModelVO> result = new ArrayList<>(mergedById.values());
        log.info(Messages.get(
                "log.application_core.model.service.impl.ai_model_business_service_impl.10", funcCodes, result.size()));
        return result;
    }

    @Override
    public List<AiModelFuncGroupVO> listAvailableModelsGroupedByFuncCodes(List<String> funcCodes) {
        return listAvailableModelsGroupedByFuncCodes(funcCodes, null, null, null);
    }

    @Override
    public List<AiModelFuncGroupVO> listAvailableModelsGroupedByFuncCodes(
            List<String> funcCodes, Long projectId, Long episodeId, Long userId) {
        if (CollectionUtil.isEmpty(funcCodes)) {
            log.info(Messages.get("log.application_core.model.service.impl.ai_model_business_service_impl.11"));
            return new ArrayList<>();
        }

        List<String> resolvedCodes = remapFuncCodesByCreationMode(funcCodes, projectId, episodeId, userId);

        List<AiModelFuncGroupVO> groups = new ArrayList<>();
        for (String funcCode : resolvedCodes) {
            if (StrUtil.isBlank(funcCode)) {
                continue;
            }
            AiModelFuncGroupVO group = new AiModelFuncGroupVO();
            group.setFuncCode(funcCode);

            RightHandAiModelFuncConfig funcConfig = queryEnabledFuncConfig(funcCode);
            if (Objects.isNull(funcConfig)) {
                log.info(Messages.get(
                        "log.application_core.model.service.impl.ai_model_business_service_impl.12", funcCode));
                groups.add(group);
                continue;
            }
            group.setFuncName(funcConfig.getFuncName());
            group.setModelType(funcConfig.getModelType());
            group.setGenerateMode(funcConfig.getGenerateMode());
            List<AiModelVO> models = resolveModelsByFuncConfig(funcConfig);
            group.setModels(models);
            if (!models.isEmpty()) {
                group.setDefaultModelCode(models.get(0).getModelCode());
            }
            groups.add(group);
        }

        log.info(Messages.get(
                "log.application_core.model.service.impl.ai_model_business_service_impl.13",
                funcCodes,
                resolvedCodes,
                groups.size()));
        return groups;
    }

    private List<String> remapFuncCodesByCreationMode(
            List<String> funcCodes, Long projectId, Long episodeId, Long userId) {
        if (CollectionUtil.isEmpty(funcCodes) || Objects.isNull(projectId) || Objects.isNull(userId)) {
            return funcCodes;
        }
        String creationMode = resolveProjectCreationMode(projectId, episodeId, userId);
        if (StrUtil.isBlank(creationMode)) {
            return funcCodes;
        }
        boolean pro = CreationModeEnum.PRO.getValue().equals(creationMode);
        LinkedHashSet<String> ordered = new LinkedHashSet<>();
        for (String code : funcCodes) {
            if (StrUtil.isBlank(code)) {
                continue;
            }
            if (pro && Objects.equals(FUNC_CODE_STORYBOARD_VIDEO, code)) {
                ordered.add(FUNC_CODE_STORYBOARD_VIDEO_MULTI_PRO);
            } else {
                ordered.add(code);
            }
        }
        return new ArrayList<>(ordered);
    }

    private String resolveProjectCreationMode(Long projectId, Long episodeId, Long userId) {
        RightHandComicProject project = rightHandComicProjectService
                .list(Wrappers.<RightHandComicProject>lambdaQuery()
                        .select(
                                RightHandComicProject::getId,
                                RightHandComicProject::getProjectType,
                                RightHandComicProject::getDefaultCreationMode)
                        .eq(RightHandComicProject::getId, projectId)
                        .eq(RightHandComicProject::getUserId, userId)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(project)) {
            return "";
        }
        if (!Objects.equals(ProjectTypeEnum.MOVIE.getValue(), project.getProjectType()) && Objects.nonNull(episodeId)) {
            RightHandComicEpisode episode = rightHandComicEpisodeService
                    .list(Wrappers.<RightHandComicEpisode>lambdaQuery()
                            .select(RightHandComicEpisode::getId, RightHandComicEpisode::getCreationMode)
                            .eq(RightHandComicEpisode::getId, episodeId)
                            .eq(RightHandComicEpisode::getProjectId, projectId)
                            .eq(RightHandComicEpisode::getUserId, userId)
                            .eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL)
                            .last("limit 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (Objects.nonNull(episode) && StrUtil.isNotBlank(episode.getCreationMode())) {
                return episode.getCreationMode().trim();
            }
        }
        return StrUtil.trimToEmpty(project.getDefaultCreationMode());
    }

    private List<Long> parseModelIdsJson(String modelIdsJson, String funcCode) {
        List<Long> ordered = new ArrayList<>();
        if (StrUtil.isBlank(modelIdsJson)) {
            return ordered;
        }
        try {
            List<?> raw = JSONUtil.parseArray(modelIdsJson).toList(Object.class);
            Set<Long> seen = new LinkedHashSet<>();
            for (Object item : raw) {
                if (Objects.isNull(item)) {
                    continue;
                }
                Long id = null;
                if (item instanceof Number) {
                    id = ((Number) item).longValue();
                } else {
                    String s = item.toString().trim();
                    if (StrUtil.isBlank(s)) {
                        continue;
                    }
                    try {
                        id = Long.parseLong(s);
                    } catch (NumberFormatException ignore) {
                    }
                }
                if (Objects.nonNull(id) && id > 0L && seen.add(id)) {
                    ordered.add(id);
                }
            }
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.application_core.model.service.impl.ai_model_business_service_impl.14",
                    funcCode,
                    StrUtil.length(modelIdsJson),
                    e.getMessage()));
        }
        return ordered;
    }

    private void applyCapabilityDefaults(AiModelVO vo) {
        String type = vo.getModelType();
        boolean isText = Objects.equals(MODEL_TYPE_TEXT, type);
        boolean isImage = Objects.equals(MODEL_TYPE_IMAGE, type);
        boolean isVideo = Objects.equals(MODEL_TYPE_VIDEO, type);

        if (Objects.isNull(vo.getSupportsTextInput())) vo.setSupportsTextInput(Boolean.TRUE);
        if (Objects.isNull(vo.getSupportsImageInput())) vo.setSupportsImageInput(isImage || isVideo);
        if (Objects.isNull(vo.getSupportsMultiImageInput())) vo.setSupportsMultiImageInput(Boolean.FALSE);

        if (Objects.isNull(vo.getMaxOutputCount())) vo.setMaxOutputCount(isImage ? 4 : 1);
        if (Objects.isNull(vo.getDefaultOutputCount())) vo.setDefaultOutputCount(1);

        if (Objects.isNull(vo.getSupportsAspectRatio())) vo.setSupportsAspectRatio(isImage || isVideo);
        if (Objects.isNull(vo.getSupportsSizePreset())) vo.setSupportsSizePreset(isImage || isVideo);
        if (Objects.isNull(vo.getSupportsDuration())) vo.setSupportsDuration(isVideo);
        if (Objects.isNull(vo.getSupportsFirstFrame())) vo.setSupportsFirstFrame(Boolean.FALSE);
        if (Objects.isNull(vo.getSupportsLastFrame())) vo.setSupportsLastFrame(Boolean.FALSE);

        if (isImage) {
            if (Boolean.TRUE.equals(vo.getSupportsSizePreset()) && StrUtil.isBlank(vo.getDefaultSizeCode()))
                vo.setDefaultSizeCode("2K");
            if (Boolean.TRUE.equals(vo.getSupportsAspectRatio()) && StrUtil.isBlank(vo.getDefaultAspectRatio()))
                vo.setDefaultAspectRatio("1:1");
        } else if (isVideo) {
            if (StrUtil.isBlank(vo.getDefaultSizeCode())) vo.setDefaultSizeCode("1080P");
            if (StrUtil.isBlank(vo.getDefaultAspectRatio())) vo.setDefaultAspectRatio("16:9");
            if (Objects.isNull(vo.getDefaultDurationSeconds())) vo.setDefaultDurationSeconds(5);
        }
    }

    private CapabilityVO parseOrDefaultCapability(String modelType, String json) {
        if (StrUtil.isNotBlank(json)) {
            try {
                CapabilityVO parsed = JSONUtil.toBean(json, CapabilityVO.class);
                if (Objects.nonNull(parsed)) {
                    if (Objects.equals(MODEL_TYPE_TEXT, modelType)) {
                        normalizeTextCapability(parsed);
                    }
                    return parsed;
                }
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.model.service.impl.ai_model_business_service_impl.15",
                                modelType,
                                StrUtil.length(json)),
                        e);
            }
        }
        return defaultCapability(modelType);
    }

    private CapabilityVO defaultCapability(String modelType) {
        CapabilityVO cap = new CapabilityVO();
        Map<String, Map<String, Object>> rules = new LinkedHashMap<>();
        if (Objects.equals(MODEL_TYPE_IMAGE, modelType)) {
            cap.setSizeOptions(Arrays.asList("1K", "2K", "4K"));
            cap.setDefaultSize("2K");
            cap.setAspectRatioOptions(
                    Arrays.asList("1:1", "2:3", "3:2", "3:4", "4:3", "7:9", "9:7", "9:16", "9:21", "16:9", "21:9"));
            cap.setDefaultAspectRatio("1:1");
            cap.setAllowCustomWH(Boolean.FALSE);
            rules.put("textToImage", buildSceneRule(true, true, null, null));
            rules.put("imageToImage", buildSceneRule(true, true, null, true));
        } else if (Objects.equals(MODEL_TYPE_VIDEO, modelType)) {
            cap.setSizeOptions(Arrays.asList("720P", "1080P"));
            cap.setDefaultSize("1080P");
            cap.setAspectRatioOptions(Arrays.asList("16:9", "9:16", "1:1", "4:3", "3:4"));
            cap.setDefaultAspectRatio("16:9");
            cap.setDurationOptions(Arrays.asList(5, 10, 15, 30));
            cap.setDefaultDurationSeconds(5);
            rules.put("textToVideo", buildSceneRule(true, true, true, null));
            rules.put("imageToVideo", buildSceneRule(true, true, true, true));
        } else {
            cap.setInputModalities(List.of("TEXT"));
            cap.setOutputModalities(List.of("TEXT"));
            cap.setSupportsImageInput(Boolean.FALSE);
            cap.setSupportsVideoInput(Boolean.FALSE);
            cap.setSupportsAudioInput(Boolean.FALSE);
            cap.setSupportsDocumentInput(Boolean.FALSE);
            cap.setMaxInputImages(0);
            cap.setMaxInputVideos(0);
            cap.setMaxInputAudios(0);
            cap.setMaxInputDocuments(0);
            cap.setSupportsReasoning(Boolean.FALSE);
            cap.setSupportsReasoningDisable(Boolean.FALSE);
            cap.setSupportsReasoningContent(Boolean.FALSE);
            cap.setReturnsReasoningContent(Boolean.FALSE);
            cap.setSupportsReasoningBudget(Boolean.FALSE);
            cap.setDefaultReasoningEnabled(Boolean.FALSE);
            cap.setAllowedReasoningLevels(List.of());
            rules.put("textOnly", buildSceneRule(false, false, false, null));
        }
        cap.setSceneRules(rules);
        return cap;
    }

    private void normalizeTextCapability(CapabilityVO cap) {
        LinkedHashSet<String> inputModalities = new LinkedHashSet<>();
        inputModalities.add("TEXT");
        if (cap.getInputModalities() != null) {
            cap.getInputModalities().stream()
                    .filter(StrUtil::isNotBlank)
                    .map(value -> value.trim().toUpperCase())
                    .forEach(inputModalities::add);
        }
        cap.setInputModalities(new ArrayList<>(inputModalities));
        if (cap.getOutputModalities() == null || cap.getOutputModalities().isEmpty()) {
            cap.setOutputModalities(List.of("TEXT"));
        }
        cap.setSupportsImageInput(
                Boolean.TRUE.equals(cap.getSupportsImageInput()) || inputModalities.contains("IMAGE"));
        cap.setSupportsVideoInput(
                Boolean.TRUE.equals(cap.getSupportsVideoInput()) || inputModalities.contains("VIDEO"));
        cap.setSupportsAudioInput(
                Boolean.TRUE.equals(cap.getSupportsAudioInput()) || inputModalities.contains("AUDIO"));
        cap.setSupportsDocumentInput(
                Boolean.TRUE.equals(cap.getSupportsDocumentInput()) || inputModalities.contains("DOCUMENT"));
        cap.setMaxInputImages(normalizeTextInputCount(cap.getSupportsImageInput(), cap.getMaxInputImages()));
        cap.setMaxInputVideos(normalizeTextInputCount(cap.getSupportsVideoInput(), cap.getMaxInputVideos()));
        cap.setMaxInputAudios(normalizeTextInputCount(cap.getSupportsAudioInput(), cap.getMaxInputAudios()));
        cap.setMaxInputDocuments(normalizeTextInputCount(cap.getSupportsDocumentInput(), cap.getMaxInputDocuments()));
        cap.setSupportsReasoning(Boolean.TRUE.equals(cap.getSupportsReasoning()));
        cap.setSupportsReasoningDisable(Boolean.TRUE.equals(cap.getSupportsReasoningDisable()));
        cap.setSupportsReasoningContent(Boolean.TRUE.equals(cap.getSupportsReasoningContent())
                || Boolean.TRUE.equals(cap.getReturnsReasoningContent()));
        cap.setReturnsReasoningContent(cap.getSupportsReasoningContent());
        cap.setSupportsReasoningBudget(Boolean.TRUE.equals(cap.getSupportsReasoningBudget()));
        cap.setDefaultReasoningEnabled(Boolean.TRUE.equals(cap.getDefaultReasoningEnabled()));
        if (cap.getAllowedReasoningLevels() == null) {
            cap.setAllowedReasoningLevels(List.of());
        }
    }

    private Integer normalizeTextInputCount(Boolean supported, Integer value) {
        if (!Boolean.TRUE.equals(supported)) {
            return 0;
        }
        return value == null || value == 0 ? 10 : Math.max(-1, value);
    }

    private Map<String, Object> buildSceneRule(
            Boolean supportsAspectRatio,
            Boolean supportsSizePreset,
            Boolean supportsDuration,
            Boolean aspectRatioFollowInput) {
        Map<String, Object> rule = new LinkedHashMap<>();
        if (Objects.nonNull(supportsAspectRatio)) rule.put("supportsAspectRatio", supportsAspectRatio);
        if (Objects.nonNull(supportsSizePreset)) rule.put("supportsSizePreset", supportsSizePreset);
        if (Objects.nonNull(supportsDuration)) rule.put("supportsDuration", supportsDuration);
        if (Objects.nonNull(aspectRatioFollowInput)) rule.put("aspectRatioFollowInput", aspectRatioFollowInput);
        return rule;
    }
}
