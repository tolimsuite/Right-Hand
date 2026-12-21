package cn.tolim.righthand.application.core.model.probe.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.model.probe.ProbeResult;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class DeepSeekProbe extends AbstractReadOnlyProbe {

    private static final String PROVIDER_CODE = "deepseek";
    private static final String MODELS_PATH = "/models";

    @Override
    public String protocol() {
        return null;
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    @Override
    public ProbeResult probeProvider(RightHandAiModel routingModel, RightHandAiProvider provider) {
        RightHandAiModel route = new RightHandAiModel();
        if (routingModel != null) route.setApiSuffix(routingModel.getApiSuffix());
        return probe(route, provider);
    }

    @Override
    protected String resolvePath(RightHandAiModel model, RightHandAiProvider provider) {
        if (Objects.isNull(model) || StrUtil.isBlank(model.getApiSuffix())) {
            return MODELS_PATH;
        }
        String derived = ProbeHttpSupport.deriveSiblingPath(
                model.getApiSuffix(),
                MODELS_PATH,
                "/beta/chat/completions",
                "/beta/completions",
                "/chat/completions",
                "/responses");
        return StrUtil.blankToDefault(derived, "/");
    }

    @Override
    protected ProbeResult interpret(RightHandAiModel model, RightHandAiProvider provider, ProbeHttpResponse response) {
        if (Objects.nonNull(model)
                && StrUtil.isNotBlank(model.getApiSuffix())
                && Objects.equals("/", resolvePath(model, provider))
                && ProbeHttpSupport.isHttpSuccess(response)) {
            ProbeResult result = ProbeResult.ok(
                    Messages.get("message.application_core.model.probe.impl.abstract_gateway_reachability_probe.1"));
            result.setDetail(
                    Messages.get("error.application_core.model.probe.impl.abstract_gateway_reachability_probe.1"));
            return result;
        }
        JSONObject root = ProbeHttpSupport.parseObject(response.body());
        JSONArray data = Objects.isNull(root) ? null : root.getJSONArray("data");
        String expected = ProbeHttpSupport.resolveModelCode(model);
        if (StrUtil.isBlank(expected) && ProbeHttpSupport.isHttpSuccess(response) && Objects.nonNull(data)) {
            return ProbeResult.ok(Messages.get(
                    "message.application_core.model.probe.impl.abstract_configurable_async_media_probe.1"));
        }
        if (ProbeHttpSupport.isHttpSuccess(response) && Objects.nonNull(data) && containsModel(data, expected)) {
            return ProbeResult.ok(Messages.get("message.application_core.model.probe.impl.deep_seek_probe.1"));
        }
        if (ProbeHttpSupport.isHttpSuccess(response) && Objects.nonNull(data)) {
            return ProbeResult.fail(
                    Messages.get("error.application_core.agent.agent_model_resolver.3"),
                    ProbeHttpSupport.detail(response));
        }
        return ProbeHttpSupport.unexpected(response);
    }

    private boolean containsModel(JSONArray data, String expected) {
        for (Object item : data) {
            if (item instanceof JSONObject model && Objects.equals(expected, model.getString("id"))) {
                return true;
            }
        }
        return false;
    }
}
