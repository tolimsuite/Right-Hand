package cn.tolim.righthand.application.core.model.probe.impl;

import cn.hutool.core.util.StrUtil;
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
public class OpenAiProviderProbe extends AbstractReadOnlyProbe {

    private static final String PROVIDER_CODE = "openai";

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
        MetadataPaths paths = resolveMetadataPaths(model);
        return StrUtil.isBlank(ProbeHttpSupport.resolveModelCode(model)) ? paths.list() : paths.exact();
    }

    @Override
    protected List<String> resolvePaths(RightHandAiModel model, RightHandAiProvider provider) {
        String modelCode = ProbeHttpSupport.resolveModelCode(model);
        MetadataPaths paths = resolveMetadataPaths(model);
        if (StrUtil.isBlank(modelCode)) {
            return List.of(paths.list());
        }
        return Objects.equals(paths.exact(), paths.list())
                ? List.of(paths.list())
                : List.of(paths.exact(), paths.list());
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
        String configured = model == null ? null : model.getApiSuffix();
        String apiRoot = StrUtil.isBlank(configured)
                ? "/v1"
                : ProbeHttpSupport.deriveSiblingPath(
                        configured,
                        "",
                        "/chat/completions",
                        "/responses",
                        "/images/{operation}",
                        "/images/generations",
                        "/images/edits");
        if (apiRoot == null) {
            return new MetadataPaths("/", "/", true);
        }
        String list = apiRoot + "/models";
        String modelCode = ProbeHttpSupport.resolveModelCode(model);
        String exact = StrUtil.isBlank(modelCode) ? list : list + '/' + ProbeHttpSupport.encodePathSegment(modelCode);
        return new MetadataPaths(exact, list, false);
    }

    private ProbeResult interpretResponse(
            RightHandAiModel model, ProbeHttpResponse response, boolean modelListFallback) {
        JSONObject root = ProbeHttpSupport.parseObject(response.body());
        String expected = ProbeHttpSupport.resolveModelCode(model);
        JSONArray data = Objects.isNull(root) ? null : root.getJSONArray("data");
        if (StrUtil.isNotBlank(expected)
                && ProbeHttpSupport.isHttpSuccess(response)
                && Objects.nonNull(root)
                && Objects.equals(expected, root.getString("id"))) {
            return ProbeResult.ok(Messages.get("message.application_core.model.probe.impl.deep_seek_probe.1"));
        }
        if (ProbeHttpSupport.isHttpSuccess(response) && Objects.nonNull(data)) {
            if (StrUtil.isBlank(expected)) {
                return ProbeResult.ok(Messages.get(
                        "message.application_core.model.probe.impl.abstract_configurable_async_media_probe.1"));
            }
            for (Object item : data) {
                if (item instanceof JSONObject itemObject && Objects.equals(expected, itemObject.getString("id"))) {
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

    private record MetadataPaths(String exact, String list, boolean gatewayOnly) {}
}
