package cn.tolim.righthand.mgt.config.test;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.application.core.model.probe.ProbeResult;
import cn.tolim.righthand.application.core.model.probe.ProviderProbe;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.relay.OfficialRelayService;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.communal.config.test.ConfigConnectivityTester;
import cn.tolim.righthand.communal.config.test.ConfigTestRequest;
import cn.tolim.righthand.communal.config.test.ConfigTestResult;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class AiModelConnectivityTester implements ConfigConnectivityTester {

    private static final String PAYLOAD_MODEL_ID = "modelId";

    private final IRightHandAiModelService modelService;

    private final IRightHandAiProviderService providerService;

    private final Map<String, ProviderProbe> probeMap = new HashMap<>();

    private final Map<String, ProviderProbe> providerProbeMap = new HashMap<>();

    private IAiModelConfigService modelConfigurations;

    @org.springframework.beans.factory.annotation.Autowired
    private java.util.List<cn.tolim.righthand.application.core.media.provider.TextProviderClient> textClients;

    @org.springframework.beans.factory.annotation.Autowired
    private AdminMediaModelTest adminMediaModelTest;

    @org.springframework.beans.factory.annotation.Autowired
    private HeartModelAdminTester heartModelAdminTester;

    @org.springframework.beans.factory.annotation.Autowired
    private OfficialRelayService relay;

    @org.springframework.beans.factory.annotation.Autowired
    public void setModelConfigurations(IAiModelConfigService modelConfigurations) {
        this.modelConfigurations = modelConfigurations;
    }

    public AiModelConnectivityTester(
            IRightHandAiModelService modelService,
            IRightHandAiProviderService providerService,
            List<ProviderProbe> probeList) {
        this.modelService = modelService;
        this.providerService = providerService;
        if (probeList != null) {
            for (ProviderProbe probe : probeList) {
                if (StrUtil.isNotBlank(probe.protocol())) {
                    this.probeMap.put(probe.protocol(), probe);
                }
                if (StrUtil.isNotBlank(probe.providerCode())) {
                    this.providerProbeMap.put(probe.providerCode(), probe);
                }
            }
        }
    }

    @Override
    public String testKey() {
        return "ai-model";
    }

    @Override
    public ConfigTestResult test(ConfigTestRequest request) {
        try {
            Long modelId = extractModelId(request);
            if (modelId == null) {
                return ConfigTestResult.fail(Messages.get("error.mgt.config.test.ai_model_connectivity_tester.1"));
            }
            RightHandAiModel model = modelService.selectRightHandAiModelById(modelId);
            if (model == null) {
                log.error(Messages.get("log.mgt.config.test.ai_model_connectivity_tester.1", modelId));
                return ConfigTestResult.fail(
                        Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"));
            }
            if (model.getProviderId() == null) {
                log.error(Messages.get("log.mgt.config.test.ai_model_connectivity_tester.2", modelId));
                return ConfigTestResult.fail(Messages.get("error.mgt.config.test.ai_model_connectivity_tester.2"));
            }
            RightHandAiProvider provider = providerService.selectRightHandAiProviderById(model.getProviderId());
            if (provider == null) {
                log.error(Messages.get("log.mgt.config.test.ai_model_connectivity_tester.3", model.getProviderId()));
                return ConfigTestResult.fail(Messages.get("error.mgt.config.test.ai_model_connectivity_tester.3"));
            }
            boolean heartManaged =
                    cn.tolim.righthand.application.core.platform.domain.model.ModelInvocationModes.isHeart(
                            model.getInvocationMode());
            if (heartManaged && !"text".equals(model.getModelType())) {
                // HEART image/video/audio models have no legacy vendor protocol client; verify against Heart directly.
                String requestedCapability =
                        request.getPayload().get("capabilityCode") instanceof String value ? value : null;
                return heartModelAdminTester.test(model, requestedCapability);
            }
            if ("image".equals(model.getModelType()) || "video".equals(model.getModelType())) {
                return adminMediaModelTest.execute(modelId, model.getModelType(), request.getPayload());
            }
            String capability = request.getPayload().get("capabilityCode") instanceof String value ? value : null;
            AiModelConfigVo config = modelConfigurations.selectForAdminTest(modelId, capability);
            if (config == null || StrUtil.isBlank(config.getBaseUrl()) || StrUtil.isBlank(config.getApiKey())) {
                return ConfigTestResult.fail(Messages.get("error.mgt.config.test.admin_media_model_test.1"));
            }
            if ("text".equals(model.getModelType())) {
                return testTextGeneration(config);
            }
            if (config.getOfficialRelayCredentialId() != null) {
                return ConfigTestResult.fail(Messages.get("error.mgt.config.test.ai_model_connectivity_tester.4"));
            }
            provider = BeanUtil.copyProperties(provider, RightHandAiProvider.class);
            provider.setBaseUrl(config.getBaseUrl());
            provider.setApiKey(config.getApiKey());
            provider.setApiSecret(config.getApiSecret());
            String providerCode = provider.getProviderCode();
            ProviderProbe probe = providerProbeMap.get(providerCode);
            if (probe != null && !probe.supportsModel(model)) {
                probe = null;
            }
            if (probe == null && StrUtil.isNotBlank(model.getProtocol())) {
                probe = probeMap.get(model.getProtocol());
            }
            ProbeResult probeResult;
            if (probe != null) {
                probeResult = probe.probe(model, provider);
            } else {
                probeResult = ProviderConnectivitySupport.checkBaseUrl(provider.getBaseUrl(), providerCode);
            }
            return toTestResult(probeResult, providerCode);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.mgt.config.test.ai_model_connectivity_tester.4",
                    e.getClass().getSimpleName()));
            return buildFail("测试执行失败", e);
        }
    }

    private ConfigTestResult testTextGeneration(AiModelConfigVo config) {
        var candidates = textClients.stream()
                .filter(client -> client.supportsProtocol(config.getProtocol()))
                .toList();
        if (candidates.size() != 1)
            return ConfigTestResult.fail(Messages.get("error.mgt.config.test.ai_model_connectivity_tester.5"));
        var client = cn.tolim.righthand.application.core.media.security.ConfidentialTextProviderClient.wrap(
                candidates.get(0));
        MediaTextGenerateRequest request = new MediaTextGenerateRequest();
        request.setModelName(config.getModelCode());
        boolean completion = "deepseek:fim".equals(config.getProtocol());
        request.setPrompt(completion ? "The number after two is" : "Reply with the single word OK.");
        var capability = ModelCapabilityResolver.parseCapability(config.getCapabilityJson());
        if (completion
                || capability != null
                        && capability.path("supportsReasoningDisable").asBoolean()) {
            request.setReasoningEnabled(false);
        }
        // Reasoning models can consume the output budget before emitting visible text.
        request.setOptions(
                completion
                        ? Map.of("suffix", ".", "max_tokens", 16)
                        : Map.of(
                                cn.tolim.righthand.application.core.media.provider.TextReasoningOptionsResolver
                                        .MAX_OUTPUT_TOKENS_KEY,
                                512));
        ProviderSubmitResult result;
        try {
            result = client.chatSync(config, request);
        } catch (RuntimeException failure) {
            if (config.getOfficialRelayCredentialId() == null) throw failure;
            return relayTextFailure(
                    config,
                    safeTextFailure(
                            config,
                            failure.getMessage(),
                            Messages.get("error.mgt.config.test.ai_model_connectivity_tester.6")));
        }
        if (result == null || StrUtil.isBlank(result.getDirectText())) {
            String reason = result == null ? null : result.getSubmissionErrorMessage();
            return relayTextFailure(
                    config,
                    safeTextFailure(
                            config, reason, Messages.get("error.mgt.config.test.ai_model_connectivity_tester.7")));
        }
        if (relay != null) relay.recordCapabilityTest(config, null);
        ConfigTestResult success = ConfigTestResult.ok(
                Messages.get("message.mgt.config.test.ai_model_connectivity_tester.1"),
                OfficialRelayService.effectiveProviderCode(config));
        if (config.getOfficialRelayCredentialId() != null) success.setDetails(relayTextRoute(config));
        String output = result.getDirectText().replace(config.getApiKey(), "[凭据已隐藏]");
        success.setOutputText(output.substring(0, Math.min(4000, output.length())));
        return success;
    }

    private static String safeTextFailure(AiModelConfigVo config, String reason, String fallback) {
        return cn.tolim.righthand.application.core.media.provider.ProviderErrorSanitizer.safeMessage(
                StrUtil.nullToEmpty(reason)
                        .replace(
                                config.getApiKey(),
                                Messages.get("error.mgt.config.test.ai_model_connectivity_tester.8")),
                fallback);
    }

    private ConfigTestResult relayTextFailure(AiModelConfigVo config, String reason) {
        var result = ConfigTestResult.fail(reason);
        if (config.getOfficialRelayCredentialId() != null) {
            if (relay != null) relay.recordCapabilityTest(config, reason);
            result.setProvider(OfficialRelayService.CODE);
            result.setDetails(relayTextRoute(config));
        }
        return result;
    }

    private static String relayTextRoute(AiModelConfigVo config) {
        return "Relay 型号 " + config.getRealModelCode() + " · " + config.getApiSuffix();
    }

    private Long extractModelId(ConfigTestRequest request) {
        if (request == null || request.getPayload() == null) {
            return null;
        }
        Object raw = request.getPayload().get(PAYLOAD_MODEL_ID);
        return Convert.toLong(raw, null);
    }

    private ConfigTestResult toTestResult(ProbeResult probeResult, String providerCode) {
        if (probeResult != null && probeResult.isOk()) {
            ConfigTestResult result = ConfigTestResult.ok(probeResult.getMessage(), providerCode);
            result.setDetails(probeResult.getDetail());
            return result;
        }
        ConfigTestResult result = ConfigTestResult.fail(
                probeResult == null
                        ? Messages.get("error.mgt.config.test.ai_model_connectivity_tester.9")
                        : probeResult.getMessage());
        if (probeResult != null) {
            result.setDetails(probeResult.getDetail());
        }
        result.setProvider(providerCode);
        return result;
    }

    private ConfigTestResult buildFail(String message, Exception e) {
        ConfigTestResult result = ConfigTestResult.fail(message);
        result.setDetails(e.getClass().getSimpleName());
        return result;
    }
}
