package cn.tolim.righthand.application.core.model.probe.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.constants.VolcengineConstants;
import cn.tolim.righthand.application.core.model.probe.ProbeResult;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONObject;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class VolcengineProbe extends AbstractReadOnlyProbe {

    @Override
    public String protocol() {
        return null;
    }

    @Override
    public String providerCode() {
        return "volcengine";
    }

    @Override
    public boolean supportsModel(RightHandAiModel model) {
        if (Objects.isNull(model)) {
            return false;
        }
        if (Objects.equals(VolcengineConstants.PROTOCOL_SEEDANCE_VIDEO, model.getProtocol())) {
            return true;
        }
        String modelCode = ProbeHttpSupport.resolveModelCode(model);
        return StrUtil.isNotBlank(modelCode)
                && modelCode.toLowerCase(Locale.ROOT).contains("seedance");
    }

    @Override
    public boolean requiresModel() {
        return true;
    }

    @Override
    protected String resolvePath(RightHandAiModel model, RightHandAiProvider provider) {
        return resolveListPath(model, provider);
    }

    @Override
    protected List<String> resolvePaths(RightHandAiModel model, RightHandAiProvider provider) {
        String probeTaskId = "cgt-" + java.util.UUID.randomUUID();
        String template = resolveTaskTemplate(model, provider);
        return List.of(
                resolveListPath(model, provider),
                ProviderEndpointUtils.normalizeTaskQueryTemplate(template).replace("%s", probeTaskId));
    }

    private String resolveTaskTemplate(RightHandAiModel model, RightHandAiProvider provider) {
        if (StrUtil.isNotBlank(provider.getTaskQuerySuffix())) {
            return provider.getTaskQuerySuffix();
        }
        return ProviderEndpointUtils.normalizeSubmitPath(model.getApiSuffix()) + "/%s";
    }

    private String resolveListPath(RightHandAiModel model, RightHandAiProvider provider) {
        String template = ProviderEndpointUtils.normalizeTaskQueryTemplate(resolveTaskTemplate(model, provider));
        String listPath = template.replaceAll("/%s(?:\\?.*)?$", "");
        if (Objects.equals(listPath, template)) {
            listPath = ProviderEndpointUtils.normalizeSubmitPath(model.getApiSuffix());
        }
        return ProbeHttpSupport.addQuery(listPath, "page_num", "1") + "&page_size=1";
    }

    @Override
    protected ProbeResult interpret(RightHandAiModel model, RightHandAiProvider provider, ProbeHttpResponse response) {
        if (ProbeBusinessResponseSupport.isKnownTaskMissing(response.body())) {
            return ProbeResult.ok(Messages.get(
                    "message.application_core.model.probe.impl.abstract_configurable_async_media_probe.1"));
        }
        JSONObject root = ProbeHttpSupport.parseObject(response.body());
        if (ProbeHttpSupport.isHttpSuccess(response)
                && Objects.nonNull(root)
                && (Objects.nonNull(root.getJSONArray("data")) || Objects.nonNull(root.getJSONArray("items")))) {
            return ProbeResult.ok(Messages.get(
                    "message.application_core.model.probe.impl.abstract_configurable_async_media_probe.1"));
        }
        return ProbeHttpSupport.unexpected(response);
    }
}
