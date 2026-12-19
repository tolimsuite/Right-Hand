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
                return ConfigTestResult.fail("缺少模型参数");
            }
            RightHandAiModel model = modelService.selectRightHandAiModelById(modelId);
            if (model == null) {
                log.error("AI 模型探活失败: 模型不存在, modelId={}", modelId);
                return ConfigTestResult.fail("模型不存在");
            }
            if (model.getProviderId() == null) {
                log.error("AI 模型探活失败: 模型未绑定服务商, modelId={}", modelId);
                return ConfigTestResult.fail("模型未绑定服务商");
            }
            RightHandAiProvider provider = providerService.selectRightHandAiProviderById(model.getProviderId());
            if (provider == null) {
                log.error("AI 模型探活失败: 服务商不存在, providerId={}", model.getProviderId());
                return ConfigTestResult.fail("服务商不存在");
            }
            if ("image".equals(model.getModelType()) || "video".equals(model.getModelType())) {
                return adminMediaModelTest.execute(modelId, model.getModelType(), request.getPayload());
            }
            String capability = request.getPayload().get("capabilityCode") instanceof String value ? value : null;
            AiModelConfigVo config = modelConfigurations.selectForAdminTest(modelId, capability);
            if (config == null || StrUtil.isBlank(config.getBaseUrl()) || StrUtil.isBlank(config.getApiKey())) {
                return ConfigTestResult.fail("模型调用地址或密钥未配置");
            }
            if ("text".equals(model.getModelType())) {
                return testTextGeneration(config);
            }
            if (config.getOfficialRelayCredentialId() != null) {
                return ConfigTestResult.fail("当前中转模型没有可用的测试方式");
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
            log.warn("AI 模型测试失败, failureType={}", e.getClass().getSimpleName());
            return buildFail("测试执行失败", e);
        }
    }

    private ConfigTestResult testTextGeneration(AiModelConfigVo config) {
        var candidates = textClients.stream()
                .filter(client -> client.supportsProtocol(config.getProtocol()))
                .toList();
        if (candidates.size() != 1) return ConfigTestResult.fail("模型调用协议缺失或不唯一");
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
        request.setOptions(
                completion
                        ? Map.of("suffix", ".", "max_tokens", 16)
                        : Map.of(
                                cn.tolim.righthand.application.core.media.provider.TextReasoningOptionsResolver
                                        .MAX_OUTPUT_TOKENS_KEY,
                                32));
        ProviderSubmitResult result;
        try {
            result = client.chatSync(config, request);
        } catch (RuntimeException failure) {
            if (config.getOfficialRelayCredentialId() == null) throw failure;
            return relayTextFailure(config, safeTextFailure(config, failure.getMessage(), "上游文本测试失败"));
        }
        if (result == null || StrUtil.isBlank(result.getDirectText())) {
            String reason = result == null ? null : result.getSubmissionErrorMessage();
            return relayTextFailure(config, safeTextFailure(config, reason, "上游未返回有效文本"));
        }
        if (relay != null) relay.recordCapabilityTest(config, null);
        ConfigTestResult success = ConfigTestResult.ok("实际生成成功", OfficialRelayService.effectiveProviderCode(config));
        if (config.getOfficialRelayCredentialId() != null) success.setDetails(relayTextRoute(config));
        String output = result.getDirectText().replace(config.getApiKey(), "[凭据已隐藏]");
        success.setOutputText(output.substring(0, Math.min(4000, output.length())));
        return success;
    }

    private static String safeTextFailure(AiModelConfigVo config, String reason, String fallback) {
        return cn.tolim.righthand.application.core.media.provider.ProviderErrorSanitizer.safeMessage(
                StrUtil.nullToEmpty(reason).replace(config.getApiKey(), "[凭据已隐藏]"), fallback);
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
        ConfigTestResult result = ConfigTestResult.fail(probeResult == null ? "测试失败" : probeResult.getMessage());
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
