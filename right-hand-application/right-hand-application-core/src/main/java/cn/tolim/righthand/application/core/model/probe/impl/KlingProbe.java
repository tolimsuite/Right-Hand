package cn.tolim.righthand.application.core.model.probe.impl;

import cn.tolim.righthand.application.core.media.constants.KlingConstants;
import cn.tolim.righthand.application.core.model.probe.ProbeResult;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class KlingProbe extends AbstractReadOnlyProbe {

    private static final int BUSINESS_OK = 0;

    @Override
    public String protocol() {
        return null;
    }

    @Override
    public String providerCode() {
        return KlingConstants.PROVIDER_CODE;
    }

    @Override
    protected String resolvePath(RightHandAiModel model, RightHandAiProvider provider) {
        return ProviderEndpointUtils.normalizeTaskQueryTemplate(provider.getTaskQuerySuffix())
                .replace("%s", ProbeHttpSupport.randomProbeId());
    }

    @Override
    protected ProbeResult interpret(RightHandAiModel model, RightHandAiProvider provider, ProbeHttpResponse response) {
        if (ProbeBusinessResponseSupport.isKnownTaskMissing(response.body())
                || ProbeBusinessResponseSupport.isKlingParameterValidation(response.body())) {
            return ProbeResult.ok(Messages.get(
                    "message.application_core.model.probe.impl.abstract_configurable_async_media_probe.1"));
        }
        JSONObject root = ProbeHttpSupport.parseObject(response.body());
        JSONArray data = Objects.isNull(root) ? null : root.getJSONArray("data");
        if (ProbeHttpSupport.isHttpSuccess(response)
                && Objects.nonNull(root)
                && Objects.equals(BUSINESS_OK, root.getInteger("code"))
                && Objects.nonNull(data)) {
            return ProbeResult.ok(Messages.get(
                    "message.application_core.model.probe.impl.abstract_configurable_async_media_probe.1"));
        }
        return ProbeHttpSupport.unexpected(response);
    }
}
