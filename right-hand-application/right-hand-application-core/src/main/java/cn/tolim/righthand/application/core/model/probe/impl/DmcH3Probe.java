package cn.tolim.righthand.application.core.model.probe.impl;

import cn.tolim.righthand.application.core.model.probe.ProbeResult;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONObject;
import org.springframework.stereotype.Component;

@Component
public class DmcH3Probe extends AbstractReadOnlyProbe {
    @Override
    public String protocol() {
        return "dmc-h3-video";
    }

    @Override
    public String providerCode() {
        return "dmc";
    }

    @Override
    protected String resolvePath(RightHandAiModel model, RightHandAiProvider provider) {
        return ProviderEndpointUtils.normalizeTaskQueryTemplate(provider.getTaskQuerySuffix())
                .replace("%s", ProbeHttpSupport.randomProbeId());
    }

    @Override
    protected ProbeResult interpret(RightHandAiModel model, RightHandAiProvider provider, ProbeHttpResponse response) {
        JSONObject root = ProbeHttpSupport.parseObject(response.body());
        if (ProbeHttpSupport.isHttpSuccess(response) && root != null && root.getJSONObject("task") != null) {
            ProbeResult result =
                    ProbeResult.ok(Messages.get("message.application_core.model.probe.impl.dmc_h3_probe.1"));
            result.setDetail(Messages.get("error.application_core.model.probe.impl.dmc_h3_probe.1"));
            return result;
        }
        if (response.status() == 404) {
            ProbeResult result = ProbeResult.ok(
                    Messages.get("message.application_core.model.probe.impl.abstract_gateway_reachability_probe.1"));
            result.setDetail(Messages.get("error.application_core.model.probe.impl.dmc_h3_probe.2"));
            return result;
        }
        return ProbeHttpSupport.unexpected(response);
    }
}
