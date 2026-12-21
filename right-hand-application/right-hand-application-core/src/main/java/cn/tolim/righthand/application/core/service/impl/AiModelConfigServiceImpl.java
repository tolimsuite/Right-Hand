package cn.tolim.righthand.application.core.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.heart.HeartGatewayConnectionService;
import cn.tolim.righthand.application.core.media.constants.KlingConstants;
import cn.tolim.righthand.application.core.media.constants.MinimaxH3Constants;
import cn.tolim.righthand.application.core.media.provider.KlingCallbackSignatureUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.RightHandUserAiConfig;
import cn.tolim.righthand.application.core.platform.domain.model.ModelInvocationModes;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserAiConfigService;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.application.core.upgrade.gateway.OfficialGatewayConfig;
import cn.tolim.righthand.application.core.upgrade.gateway.OfficialGatewayConfigProvider;
import cn.tolim.righthand.communal.satoken.LoginHelper;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@RequiredArgsConstructor
@Service
@org.springframework.transaction.annotation.Transactional(readOnly = true)
public class AiModelConfigServiceImpl implements IAiModelConfigService {

    private final IRightHandAiModelService rightHandAiModelService;
    private final IRightHandAiProviderService rightHandAiProviderService;
    private final IRightHandUserAiConfigService rightHandUserAiConfigService;
    private final OfficialGatewayConfigProvider officialGatewayConfigProvider;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.tokendance.credential.TokenDanceCredentialStore
            tokenDanceCredentialStore;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelDefinitionService modelDefinitions;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelInvocationResolver invocationResolver;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelBusinessBindingService modelBusinessBindings;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.platform.service.support.ModelConnectionStore modelConnectionStore;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.relay.OfficialRelayService officialRelay;

    @org.springframework.beans.factory.annotation.Autowired
    private HeartGatewayConnectionService heartGatewayConnection;

    private static final String STATUS_NORMAL = "0";
    private static final String DEL_FLAG_NORMAL = "0";

    @Override
    public AiModelConfigVo selectByModelCode(String modelCode) {
        return selectByModelCodeForUser(modelCode, getCurrentUserIdSafe(), null);
    }

    @Override
    public AiModelConfigVo selectByModelCodeForUser(String modelCode, Long userId) {
        return selectByModelCodeForUser(modelCode, userId, null);
    }

    @Override
    public AiModelConfigVo selectByModelCodeForUser(String modelCode, Long userId, String capabilityCode) {
        var alias = modelDefinitions.alias(modelCode);
        if (alias != null) return resolveAlias(alias, userId, capabilityCode);
        RightHandAiModel model = rightHandAiModelService.getOne(
                Wrappers.<RightHandAiModel>lambdaQuery()
                        .eq(RightHandAiModel::getModelCode, modelCode)
                        .eq(RightHandAiModel::getStatus, STATUS_NORMAL)
                        .eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL)
                        .last("limit 1"),
                false);
        return buildForCapability(model, userId, capabilityCode, null);
    }

    @Override
    public AiModelConfigVo selectByCategoryWithHighestPriority(String category) {
        RightHandAiModel model = rightHandAiModelService.getOne(
                Wrappers.<RightHandAiModel>lambdaQuery()
                        .eq(RightHandAiModel::getModelType, category)
                        .eq(RightHandAiModel::getStatus, STATUS_NORMAL)
                        .eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByDesc(RightHandAiModel::getPriority)
                        .last("limit 1"),
                false);
        return buildConfigVo(model);
    }

    @Override
    public AiModelConfigVo selectFallbackByCategoryAndLessPriority(String category, Integer currentPriority) {
        RightHandAiModel model = rightHandAiModelService.getOne(
                Wrappers.<RightHandAiModel>lambdaQuery()
                        .eq(RightHandAiModel::getModelType, category)
                        .eq(RightHandAiModel::getStatus, STATUS_NORMAL)
                        .eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL)
                        .lt(RightHandAiModel::getPriority, currentPriority)
                        .orderByDesc(RightHandAiModel::getPriority)
                        .last("limit 1"),
                false);
        return buildConfigVo(model);
    }

    @Override
    public AiModelConfigVo selectByModelId(Long modelId) {
        cn.tolim.righthand.application.core.platform.domain.RightHandAiModelAlias alias =
                modelDefinitions.alias(modelId);
        if (alias != null) return resolveAlias(alias, getCurrentUserIdSafe());
        RightHandAiModel model = rightHandAiModelService.getById(modelId);
        if (model == null || !STATUS_NORMAL.equals(model.getStatus()) || !DEL_FLAG_NORMAL.equals(model.getDelFlag())) {
            return null;
        }
        return buildConfigVo(model);
    }

    private AiModelConfigVo buildConfigVo(RightHandAiModel model) {
        return buildConfigVo(model, getCurrentUserIdSafe());
    }

    @Override
    public AiModelConfigVo selectForAdminTest(Long modelId, String capabilityCode) {
        RightHandAiModel model = rightHandAiModelService.getById(modelId);
        if (model == null || !STATUS_NORMAL.equals(model.getStatus()) || !DEL_FLAG_NORMAL.equals(model.getDelFlag())) {
            return null;
        }
        Long revision = Boolean.TRUE.equals(model.getDedicatedConnectionEnabled())
                ? model.getDedicatedConnectionRevision()
                : null;
        return buildConfigVo(model, null, false, revision, true, capabilityCode);
    }

    private AiModelConfigVo buildConfigVo(RightHandAiModel model, Long userId) {
        return buildForCapability(model, userId, null, null);
    }

    private AiModelConfigVo buildForCapability(
            RightHandAiModel model, Long userId, String capabilityCode, String bindingCode) {
        Long revision = model == null || !Boolean.TRUE.equals(model.getDedicatedConnectionEnabled())
                ? null
                : model.getDedicatedConnectionRevision();
        return buildConfigVo(model, userId, false, revision, false, capabilityCode, bindingCode);
    }

    @Override
    public AiModelConfigVo selectTaskCredentials(Long modelId, String modelCode, Long userId) {
        RightHandAiModel model = rightHandAiModelService.getById(modelId);
        if (!matchesSnapshotIdentity(model, modelCode)) return null;
        return buildConfigVo(model, userId, true, null, false);
    }

    @Override
    public AiModelConfigVo selectTaskCredentials(
            Long modelId, String modelCode, Long userId, String capabilityCode, String bindingCode) {
        AiModelConfigVo credentials = selectTaskCredentials(modelId, modelCode, userId);
        if (credentials == null) return null;
        String providerQueryPath = credentials.getTaskQuerySuffix();
        credentials.setTaskQuerySuffix(null);
        if (StrUtil.isBlank(capabilityCode) || StrUtil.isBlank(bindingCode)) return credentials;
        modelDefinitions.definitions(modelId).stream()
                .filter(definition -> java.util.Objects.equals(capabilityCode, definition.getCode()))
                .flatMap(definition -> definition.getBindings() == null
                        ? java.util.stream.Stream.empty()
                        : definition.getBindings().stream())
                .filter(route -> java.util.Objects.equals(bindingCode, route.getCode()))
                .findFirst()
                .ifPresent(route -> {
                    credentials.setCapabilityCode(capabilityCode);
                    credentials.setBindingCode(bindingCode);
                    credentials.setProtocol(route.getProtocol());
                    credentials.setTaskQuerySuffix(
                            StrUtil.isNotBlank(route.getTaskQuerySuffix())
                                    ? route.getTaskQuerySuffix()
                                    : providerQueryPath);
                });
        return credentials;
    }

    @Override
    public AiModelConfigVo selectDedicatedTaskCredentials(Long modelId, String modelCode, Long revision) {
        RightHandAiModel model = rightHandAiModelService.getById(modelId);
        if (!matchesSnapshotIdentity(model, modelCode)) return null;
        return buildConfigVo(model, null, true, revision, false);
    }

    private boolean matchesSnapshotIdentity(RightHandAiModel model, String code) {
        if (model == null) return false;
        if (java.util.Objects.equals(model.getModelCode(), code)) return true;
        var alias = modelDefinitions.alias(code);
        return alias != null
                && java.util.Objects.equals(alias.getModelId(), model.getId())
                && java.util.Objects.equals(alias.getLegacyModelCode(), code);
    }

    private AiModelConfigVo buildConfigVo(
            RightHandAiModel model, Long userId, boolean existingTask, Long dedicatedRevision, boolean adminTest) {
        return buildConfigVo(model, userId, existingTask, dedicatedRevision, adminTest, null);
    }

    private AiModelConfigVo buildConfigVo(
            RightHandAiModel model,
            Long userId,
            boolean existingTask,
            Long dedicatedRevision,
            boolean adminTest,
            String capabilityCode) {
        return buildConfigVo(model, userId, existingTask, dedicatedRevision, adminTest, capabilityCode, null);
    }

    private AiModelConfigVo buildConfigVo(
            RightHandAiModel model,
            Long userId,
            boolean existingTask,
            Long dedicatedRevision,
            boolean adminTest,
            String capabilityCode,
            String bindingCode) {
        if (model == null) return null;
        RightHandAiProvider provider = rightHandAiProviderService.getById(model.getProviderId());
        if (provider == null) {
            log.error(Messages.get(
                    "log.application_core.service.impl.ai_model_config_service_impl.1",
                    model.getId(),
                    model.getProviderId()));
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.ai_model_config_service_impl.1"));
        }

        AiModelConfigVo vo = new AiModelConfigVo();
        vo.setId(model.getId());
        vo.setConfigVersion(model.getConfigVersion());
        vo.setProviderId(model.getProviderId());
        vo.setModelCode(model.getModelCode());
        String effectiveRealModelCode =
                StrUtil.isNotBlank(model.getRealModelCode()) ? model.getRealModelCode() : model.getModelCode();
        vo.setRealModelCode(effectiveRealModelCode);
        vo.setModelName(model.getModelName());
        vo.setModelType(model.getModelType());
        vo.setGenerateMode(model.getGenerateMode());
        vo.setCostCredits(model.getCostCredits());
        vo.setBillingMultiplier(model.getBillingMultiplier());
        vo.setApiVersion(model.getApiVersion());
        vo.setApiSuffix(model.getApiSuffix());
        vo.setProtocol(model.getProtocol());
        vo.setInvocationMode(model.getInvocationMode());
        vo.setHeartRouteKey(model.getHeartRouteKey());
        if (!cn.tolim.righthand.application.core.platform.domain.model.ModelInvocationModes.isHeart(
                        vo.getInvocationMode())
                && StrUtil.isNotBlank(vo.getHeartRouteKey())) {
            // A Heart route key wins over a legacy DIRECT default: all
            // route-key models now execute through Heart full orchestration.
            vo.setInvocationMode(cn.tolim.righthand.application.core.platform.domain.model.ModelInvocationModes.HEART);
        }
        vo.setPriority(model.getPriority());
        vo.setImageRefine(model.getImageRefine());
        vo.setBillingMode(model.getBillingMode());
        vo.setBillingRuleJson(model.getBillingRuleJson());
        vo.setBillingVersion(model.getBillingVersion());
        vo.setIsFree(Boolean.TRUE.equals(model.getIsFree()));
        vo.setTaskQuerySuffix(provider.getTaskQuerySuffix());
        vo.setProviderCode(provider.getProviderCode());
        vo.setProviderName(provider.getProviderName());
        vo.setScheduleStrategyJson(model.getScheduleStrategyJson());
        vo.setSupportsCallback(provider.getSupportsCallback());
        vo.setProviderScheduleStrategyJson(provider.getScheduleStrategyJson());
        vo.setSupportsTextInput(model.getSupportsTextInput());
        vo.setSupportsSystemPrompt(model.getSupportsSystemPrompt());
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
        vo.setCapabilityJson(model.getCapabilityJson());
        vo.setParamMappingJson(model.getParamMappingJson());

        vo.setAuthHeader(provider.getAuthHeader());
        vo.setAuthPrefix(provider.getAuthPrefix());
        vo.setExtraHeadersJson(dedicatedRevision == null ? provider.getExtraHeaders() : null);
        vo.setExtraBodyJson(provider.getExtraBody());
        vo.setExtraQueryJson(dedicatedRevision == null ? provider.getExtraQuery() : null);
        vo.setModelExtraBodyJson(model.getExtraBody());

        if (ModelInvocationModes.isHeart(model.getInvocationMode())) {
            heartGatewayConnection.apply(vo, model.getHeartRouteKey());
            if (existingTask) return vo;
            if (StrUtil.isBlank(bindingCode)) return invocationResolver.select(vo, capabilityCode);
            return invocationResolver.select(vo, capabilityCode, bindingCode);
        }
        if (existingTask) {
            applyDirectConnection(vo, model, provider, userId, dedicatedRevision, adminTest);
            return vo;
        }
        var relay = officialRelay == null ? null : officialRelay.selectedConnection(model, provider);
        if (relay == null) {
            applyCurrentDirectConnection(vo, model, provider, userId, dedicatedRevision, adminTest);
        } else {
            vo.setInvocationConnection((config, route) -> {
                config.setDedicatedConnectionRevision(null);
                config.setCredentialVersion(null);
                config.setOfficialRelayCredentialId(null);
                config.setOfficialRelayProviderId(null);
                config.setOfficialRelayUpstream(null);
                relay.accept(config);
            });
        }
        if (StrUtil.isBlank(bindingCode)) return invocationResolver.select(vo, capabilityCode);
        return invocationResolver.select(vo, capabilityCode, bindingCode);
    }

    private void applyCurrentDirectConnection(
            AiModelConfigVo config,
            RightHandAiModel model,
            RightHandAiProvider provider,
            Long userId,
            Long dedicatedRevision,
            boolean adminTest) {
        if (!STATUS_NORMAL.equals(provider.getStatus())
                || cn.tolim.righthand.application.core.relay.OfficialRelayService.CODE.equals(
                        provider.getProviderCode())) {
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.ai_model_config_service_impl.2"));
        }
        if (Boolean.TRUE.equals(model.getDedicatedConnectionEnabled()) && dedicatedRevision == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.ai_model_config_service_impl.3"));
        }
        applyDirectConnection(config, model, provider, userId, dedicatedRevision, adminTest);
    }

    private void applyDirectConnection(
            AiModelConfigVo vo,
            RightHandAiModel model,
            RightHandAiProvider provider,
            Long userId,
            Long dedicatedRevision,
            boolean adminTest) {
        String effectiveBaseUrl = provider.getBaseUrl();
        String effectiveApiKey = provider.getApiKey();
        String effectiveApiSecret = provider.getApiSecret();
        boolean tokenDance = "tokendance".equalsIgnoreCase(StrUtil.trim(provider.getProviderCode()));
        Integer credentialVersion = null;
        if (dedicatedRevision != null) {
            var connection = modelConnectionStore.load(model.getId(), dedicatedRevision);
            effectiveBaseUrl = connection.baseUrl();
            effectiveApiKey = connection.apiKey();
            effectiveApiSecret = null;
        } else if (tokenDance) {
            cn.tolim.righthand.application.core.tokendance.credential.ResolvedTokenDanceCredential credential =
                    tokenDanceCredentialStore.requireActive(provider.getId());
            effectiveApiKey = credential.getApiKey();
            credentialVersion = credential.getCredentialVersion();
            effectiveApiSecret = null;
        }

        OfficialGatewayConfig officialGateway = adminTest ? null : officialGatewayConfigProvider.getConfig();
        if (officialGateway != null
                && dedicatedRevision == null
                && officialGateway.isEnabled()
                && StrUtil.isNotBlank(officialGateway.getBaseUrl())
                && !officialGateway.isExcluded(model.getId(), provider.getId())
                && supportsOfficialGateway(model, provider)) {
            effectiveBaseUrl = officialGateway.resolveBaseUrl(provider.getProviderCode());
            if (StrUtil.isNotBlank(officialGateway.getApiKey())) {
                effectiveApiKey = officialGateway.getApiKey();
            }
        }

        if (dedicatedRevision == null && userId != null && !tokenDance) {
            RightHandUserAiConfig userConfig = rightHandUserAiConfigService.getOne(
                    Wrappers.<RightHandUserAiConfig>lambdaQuery()
                            .eq(RightHandUserAiConfig::getUserId, userId)
                            .eq(RightHandUserAiConfig::getProviderId, provider.getId())
                            .eq(RightHandUserAiConfig::getDelFlag, DEL_FLAG_NORMAL)
                            .last("limit 1"),
                    false);
            if (userConfig != null && STATUS_NORMAL.equals(userConfig.getIsEnable())) {
                if (StringUtils.isNotEmpty(userConfig.getCustomBaseUrl())) {
                    effectiveBaseUrl = userConfig.getCustomBaseUrl();
                }
                boolean customApiKeyEnabled = StrUtil.isNotBlank(userConfig.getCustomApiKey());
                if (customApiKeyEnabled) {
                    effectiveApiKey = userConfig.getCustomApiKey();
                }
                if (isKlingProvider(provider) && customApiKeyEnabled) {
                    effectiveApiSecret = KlingCallbackSignatureUtil.hasValidSecret(userConfig.getCustomApiSecret())
                            ? userConfig.getCustomApiSecret()
                            : null;
                } else if (!isKlingProvider(provider) && StringUtils.isNotEmpty(userConfig.getCustomApiSecret())) {
                    effectiveApiSecret = userConfig.getCustomApiSecret();
                }
            }
        }

        vo.setBaseUrl(effectiveBaseUrl);
        vo.setApiKey(effectiveApiKey);
        vo.setApiSecret(effectiveApiSecret);
        vo.setCredentialVersion(credentialVersion);
        vo.setDedicatedConnectionRevision(dedicatedRevision);
    }

    @Override
    public AiModelConfigVo selectByModelCode(String modelCode, String capabilityCode) {
        return selectByModelCodeForUser(modelCode, getCurrentUserIdSafe(), capabilityCode);
    }

    @Override
    public AiModelConfigVo selectByModelId(Long modelId, String capabilityCode) {
        if (modelId == null) return null;
        var alias = modelDefinitions.alias(modelId);
        if (alias != null) return resolveAlias(alias, getCurrentUserIdSafe(), capabilityCode);
        var model = rightHandAiModelService.getById(modelId);
        if (model == null || !STATUS_NORMAL.equals(model.getStatus()) || !DEL_FLAG_NORMAL.equals(model.getDelFlag()))
            return null;
        return buildForCapability(model, getCurrentUserIdSafe(), capabilityCode, null);
    }

    @Override
    public AiModelConfigVo selectForBusiness(String modelCode, String funcCode, String capabilityCode) {
        AiModelConfigVo config = selectByModelCode(modelCode, capabilityCode);
        if (config == null) return null;
        String selected = modelBusinessBindings.capability(config.getId(), funcCode, capabilityCode);
        config.setBusinessFuncCode(funcCode);
        invocationResolver.selectBusinessBinding(config, funcCode, selected);
        if (config.getResolvedDefinition() != null) {
            var definition =
                    cn.tolim.righthand.application.core.model.definition.ModelSchemaPresentation.withBusinessDefaults(
                            config.getResolvedDefinition(), config.getBusinessDefaultsJson());
            var route = definition.getBindings().stream()
                    .filter(binding -> java.util.Objects.equals(binding.getCode(), config.getBindingCode()))
                    .findFirst()
                    .orElse(null);
            cn.tolim.righthand.application.core.model.definition.ModelInvocationResolver.applyResolvedPresentation(
                    config, definition, route);
        }
        return config;
    }

    private AiModelConfigVo resolveAlias(
            cn.tolim.righthand.application.core.platform.domain.RightHandAiModelAlias alias, Long userId) {
        return resolveAlias(alias, userId, null);
    }

    private AiModelConfigVo resolveAlias(
            cn.tolim.righthand.application.core.platform.domain.RightHandAiModelAlias alias,
            Long userId,
            String requested) {
        RightHandAiModel model = rightHandAiModelService.getById(alias.getModelId());
        if (model == null || !STATUS_NORMAL.equals(model.getStatus()) || !DEL_FLAG_NORMAL.equals(model.getDelFlag()))
            return null;
        boolean useAlias = StrUtil.isBlank(requested) || java.util.Objects.equals(requested, alias.getCapabilityCode());
        return buildForCapability(
                model,
                userId,
                useAlias ? alias.getCapabilityCode() : requested,
                useAlias ? alias.getBindingCode() : null);
    }

    private boolean supportsOfficialGateway(RightHandAiModel model, RightHandAiProvider provider) {
        return !isKlingProvider(provider)
                && !"tokendance".equalsIgnoreCase(StrUtil.trim(provider.getProviderCode()))
                && !MinimaxH3Constants.PROTOCOL_VIDEO.equalsIgnoreCase(StrUtil.trim(model.getProtocol()));
    }

    private boolean isKlingProvider(RightHandAiProvider provider) {
        return KlingConstants.PROVIDER_CODE.equalsIgnoreCase(StrUtil.trim(provider.getProviderCode()));
    }

    private Long getCurrentUserIdSafe() {
        if (!LoginHelper.isLogin()) {
            return null;
        }
        return LoginHelper.getUserId();
    }
}
