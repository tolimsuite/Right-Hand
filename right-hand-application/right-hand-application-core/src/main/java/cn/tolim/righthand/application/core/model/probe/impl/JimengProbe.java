package cn.tolim.righthand.application.core.model.probe.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.tolim.righthand.application.core.media.constants.JimengConstants;
import cn.tolim.righthand.application.core.media.provider.volcengine.VolcengineVisualSigner;
import cn.tolim.righthand.application.core.model.probe.ProbeResult;
import cn.tolim.righthand.application.core.model.probe.ProviderProbe;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class JimengProbe implements ProviderProbe {

    @Override
    public String protocol() {
        return null;
    }

    @Override
    public String providerCode() {
        return JimengConstants.PROVIDER_CODE;
    }

    @Override
    public boolean supportsModel(RightHandAiModel model) {
        return StrUtil.isNotBlank(resolveReqKey(model));
    }

    @Override
    public boolean requiresModel() {
        return true;
    }

    @Override
    public ProbeResult probe(RightHandAiModel model, RightHandAiProvider provider) {
        ProbeResult invalidProvider = ProbeHttpSupport.validateProvider(provider);
        if (Objects.nonNull(invalidProvider)) {
            return invalidProvider;
        }
        if (StrUtil.isBlank(provider.getApiSecret())) {
            return ProbeResult.fail(
                    Messages.get("error.application_core.model.probe.impl.jimeng_probe.1"),
                    Messages.get("error.application_core.model.probe.impl.jimeng_probe.2"));
        }
        String reqKey = resolveReqKey(model);
        if (StrUtil.isBlank(reqKey)) {
            return ProbeResult.fail(
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.6"),
                    Messages.get("error.application_core.model.probe.impl.jimeng_probe.3"));
        }
        String signedPath;
        String fullUrl;
        String host;
        try {
            signedPath = resolveSignedPath(model);
            fullUrl = ProviderEndpointUtils.buildSubmitUrl(provider.getBaseUrl(), signedPath);
            host = URI.create(fullUrl).getHost();
        } catch (IllegalArgumentException e) {
            log.error(Messages.get(
                    "log.application_core.model.probe.impl.jimeng_probe.1",
                    provider.getProviderCode(),
                    e.getMessage()));
            return ProbeResult.fail(
                    Messages.get("error.application_core.model.probe.impl.jimeng_probe.4"), e.getMessage());
        }
        Map<String, String> query = new LinkedHashMap<>();
        query.put(JimengConstants.QUERY_ACTION, JimengConstants.ACTION_QUERY);
        query.put(JimengConstants.QUERY_VERSION, JimengConstants.API_VERSION);
        fullUrl = fullUrl
                + '?'
                + JimengConstants.QUERY_ACTION
                + '='
                + JimengConstants.ACTION_QUERY
                + '&'
                + JimengConstants.QUERY_VERSION
                + '='
                + JimengConstants.API_VERSION;

        JimengQueryProbeRequest requestBody = new JimengQueryProbeRequest();
        requestBody.setReqKey(reqKey);
        requestBody.setTaskId(ProbeHttpSupport.randomNumericTaskId());
        String jsonBody = JSON.toJSONString(requestBody);

        Map<String, String> signedHeaders;
        try {
            signedHeaders = VolcengineVisualSigner.sign(
                    provider.getApiKey(),
                    provider.getApiSecret(),
                    JimengConstants.REGION,
                    JimengConstants.SERVICE,
                    host,
                    "POST",
                    signedPath,
                    query,
                    JimengConstants.CONTENT_TYPE_JSON,
                    jsonBody);
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.application_core.model.probe.impl.jimeng_probe.2",
                    provider.getProviderCode(),
                    e.getMessage()));
            return ProbeResult.fail(
                    Messages.get("error.communal.integration.oss.core.oss_template.8"),
                    e.getClass().getSimpleName() + ": " + e.getMessage());
        }

        HttpRequest request = HttpRequest.post(fullUrl).body(jsonBody);
        for (Map.Entry<String, String> entry : signedHeaders.entrySet()) {
            request.header(entry.getKey(), entry.getValue(), true);
        }
        try {
            ProbeHttpResponse response = ProbeHttpSupport.execute(request);
            ProbeResult commonFailure = ProbeHttpSupport.classifyCommonFailure(response);
            if (Objects.nonNull(commonFailure)) {
                return commonFailure;
            }
            JSONObject root = ProbeHttpSupport.parseObject(response.body());
            JSONObject data = Objects.isNull(root) ? null : root.getJSONObject(JimengConstants.RESP_DATA);
            if (ProbeHttpSupport.isHttpSuccess(response)
                    && Objects.nonNull(root)
                    && Objects.nonNull(data)
                    && Objects.equals(JimengConstants.RESP_CODE_SUCCESS, root.getInteger(JimengConstants.RESP_CODE))
                    && Objects.equals(
                            JimengConstants.VENDOR_STATUS_NOT_FOUND, data.getString(JimengConstants.RESP_STATUS))) {
                return ProbeResult.ok(Messages.get(
                        "message.application_core.model.probe.impl.abstract_configurable_async_media_probe.1"));
            }
            return ProbeHttpSupport.unexpected(response);
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.application_core.model.probe.impl.jimeng_probe.3",
                    provider.getProviderCode(),
                    e.getMessage()));
            return ProbeResult.fail(
                    Messages.get("error.application_core.model.probe.impl.abstract_read_only_probe.4"),
                    e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    private String resolveReqKey(RightHandAiModel model) {
        if (Objects.isNull(model)) {
            return null;
        }
        String reqKey = lookupReqKey(model.getRealModelCode());
        return StrUtil.isNotBlank(reqKey) ? reqKey : lookupReqKey(model.getModelCode());
    }

    private String lookupReqKey(String modelCode) {
        if (StrUtil.isBlank(modelCode)) {
            return null;
        }
        String normalized = modelCode.trim().toLowerCase(java.util.Locale.ROOT);
        String imageReqKey = JimengConstants.MODEL_CODE_TO_REQ_KEY.get(normalized);
        if (StrUtil.isNotBlank(imageReqKey)) {
            return imageReqKey;
        }
        String videoReqKey = JimengConstants.VIDEO_MODEL_CODE_TO_REQ_KEY.get(normalized);
        if (StrUtil.isNotBlank(videoReqKey)) {
            return videoReqKey;
        }
        if (JimengConstants.MODEL_CODE_TO_REQ_KEY.containsValue(normalized)
                || JimengConstants.VIDEO_MODEL_CODE_TO_REQ_KEY.containsValue(normalized)) {
            return normalized;
        }
        return null;
    }

    private String resolveSignedPath(RightHandAiModel model) {
        String path = Objects.isNull(model) ? null : model.getApiSuffix();
        String normalized = ProviderEndpointUtils.normalizeSubmitPath(path);
        if (normalized.contains("?")) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.4"));
        }
        return normalized;
    }
}
