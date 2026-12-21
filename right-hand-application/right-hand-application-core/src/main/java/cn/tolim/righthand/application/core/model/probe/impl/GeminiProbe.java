package cn.tolim.righthand.application.core.model.probe.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.tolim.righthand.application.core.model.probe.ProbeResult;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class GeminiProbe extends AbstractReadOnlyProbe {

    private static final String PROVIDER_CODE = "gemini";
    private static final String DEFAULT_TEMPLATE = "/v1beta/models/{model}:generateContent";
    private static final String MODEL_PLACEHOLDER = "{model}";
    private static final String GENERATE_OPERATION = ":generateContent";
    private static final String API_KEY_HEADER = "x-goog-api-key";

    @Override
    public String protocol() {
        return null;
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    @Override
    protected String resolvePath(RightHandAiModel model, RightHandAiProvider provider) {
        String modelCode = normalizeModelCode(ProbeHttpSupport.resolveModelCode(model));
        MetadataPaths paths = resolveMetadataPaths(model);
        return StrUtil.isBlank(modelCode) ? paths.list() : paths.exact();
    }

    @Override
    protected List<String> resolvePaths(RightHandAiModel model, RightHandAiProvider provider) {
        String modelCode = normalizeModelCode(ProbeHttpSupport.resolveModelCode(model));
        MetadataPaths paths = resolveMetadataPaths(model);
        if (StrUtil.isBlank(modelCode)) {
            return List.of(paths.list());
        }
        return Objects.equals(paths.exact(), paths.list())
                ? List.of(paths.list())
                : List.of(paths.exact(), paths.list());
    }

    @Override
    protected void applyAuth(HttpRequest request, RightHandAiProvider provider) {
        request.header(API_KEY_HEADER, provider.getApiKey(), true);
    }

    @Override
    protected ProbeResult interpret(RightHandAiModel model, RightHandAiProvider provider, ProbeHttpResponse response) {
        return interpretResponse(model, response, false);
    }

    @Override
    protected ProbeResult interpretPath(
            RightHandAiModel model, RightHandAiProvider provider, String path, ProbeHttpResponse response) {
        MetadataPaths paths = resolveMetadataPaths(model);
        if (paths.gatewayOnly() && ProbeHttpSupport.isHttpSuccess(response)) {
            ProbeResult result = ProbeResult.ok(
                    Messages.get("message.application_core.model.probe.impl.abstract_gateway_reachability_probe.1"));
            result.setDetail(
                    Messages.get("error.application_core.model.probe.impl.abstract_gateway_reachability_probe.1"));
            return result;
        }
        return interpretResponse(model, response, Objects.equals(paths.list(), path));
    }

    private MetadataPaths resolveMetadataPaths(RightHandAiModel model) {
        String configured = Objects.isNull(model) || StrUtil.isBlank(model.getApiSuffix())
                ? DEFAULT_TEMPLATE
                : model.getApiSuffix();
        String normalized = cn.tolim.righthand.communal.utils.ProviderEndpointUtils.normalizeSubmitPath(configured);
        String path = normalized.split("\\?", 2)[0];
        String modelCode = normalizeModelCode(ProbeHttpSupport.resolveModelCode(model));
        String encodedModel = ProbeHttpSupport.encodePathSegment(modelCode);
        String exact;
        String list;
        int placeholderIndex = path.indexOf(MODEL_PLACEHOLDER);
        if (placeholderIndex >= 0 && placeholderIndex == path.lastIndexOf(MODEL_PLACEHOLDER)) {
            String metadataTemplate = stripGenerateOperation(path);
            exact = StrUtil.isBlank(modelCode)
                    ? metadataTemplate
                    : metadataTemplate.replace(MODEL_PLACEHOLDER, encodedModel);
            list = metadataTemplate.substring(0, metadataTemplate.indexOf(MODEL_PLACEHOLDER));
            list = StrUtil.removeSuffix(list, "/");
        } else if (placeholderIndex < 0 && path.endsWith("/")) {
            list = StrUtil.removeSuffix(path, "/");
            exact = StrUtil.isBlank(modelCode) ? list : path + encodedModel;
        } else if (placeholderIndex < 0 && path.endsWith(GENERATE_OPERATION)) {
            exact = stripGenerateOperation(path);
            int slash = exact.lastIndexOf('/');
            if (slash <= 0) {
                return new MetadataPaths("/", "/", true);
            }
            list = exact.substring(0, slash);
        } else {
            return new MetadataPaths("/", "/", true);
        }
        return new MetadataPaths(exact, ProbeHttpSupport.addQuery(list, "pageSize", "1"), false);
    }

    private String stripGenerateOperation(String path) {
        return path.endsWith(GENERATE_OPERATION)
                ? path.substring(0, path.length() - GENERATE_OPERATION.length())
                : path;
    }

    private ProbeResult interpretResponse(
            RightHandAiModel model, ProbeHttpResponse response, boolean modelListFallback) {
        JSONObject root = ProbeHttpSupport.parseObject(response.body());
        String modelCode = normalizeModelCode(ProbeHttpSupport.resolveModelCode(model));
        JSONArray models = Objects.isNull(root) ? null : root.getJSONArray("models");
        String expected = "models/" + modelCode;
        if (ProbeHttpSupport.isHttpSuccess(response)
                && Objects.nonNull(root)
                && Objects.equals(expected, root.getString("name"))) {
            return ProbeResult.ok(Messages.get("message.application_core.model.probe.impl.deep_seek_probe.1"));
        }
        if (ProbeHttpSupport.isHttpSuccess(response) && Objects.nonNull(models)) {
            if (StrUtil.isBlank(modelCode)) {
                return ProbeResult.ok(Messages.get(
                        "message.application_core.model.probe.impl.abstract_configurable_async_media_probe.1"));
            }
            for (Object item : models) {
                if (item instanceof JSONObject itemObject && Objects.equals(expected, itemObject.getString("name"))) {
                    return ProbeResult.ok(Messages.get("message.application_core.model.probe.impl.deep_seek_probe.1"));
                }
            }
            if (modelListFallback) {
                ProbeResult result =
                        ProbeResult.ok(Messages.get("message.application_core.model.probe.impl.agnes_probe.1"));
                result.setDetail(Messages.get("error.application_core.model.probe.impl.agnes_probe.1"));
                return result;
            }
            return ProbeResult.fail(
                    Messages.get("error.application_core.agent.agent_model_resolver.3"),
                    ProbeHttpSupport.detail(response));
        }
        if (ProbeBusinessResponseSupport.isKnownModelMissing(response.body())) {
            return ProbeResult.fail(
                    Messages.get("error.application_core.agent.agent_model_resolver.3"),
                    ProbeHttpSupport.detail(response));
        }
        return ProbeHttpSupport.unexpected(response);
    }

    private String normalizeModelCode(String modelCode) {
        if (StrUtil.isBlank(modelCode)) {
            return modelCode;
        }
        String normalized = modelCode.trim();
        return normalized.startsWith("models/") ? normalized.substring("models/".length()) : normalized;
    }

    private record MetadataPaths(String exact, String list, boolean gatewayOnly) {}
}
