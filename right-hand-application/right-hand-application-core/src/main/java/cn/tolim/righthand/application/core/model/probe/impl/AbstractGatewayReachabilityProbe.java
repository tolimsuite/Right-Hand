package cn.tolim.righthand.application.core.model.probe.impl;

import cn.tolim.righthand.application.core.model.probe.ProbeResult;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.support.i18n.Messages;

public abstract class AbstractGatewayReachabilityProbe extends AbstractReadOnlyProbe {

    @Override
    protected String resolvePath(RightHandAiModel model, RightHandAiProvider provider) {
        return "/";
    }

    @Override
    protected ProbeResult interpret(RightHandAiModel model, RightHandAiProvider provider, ProbeHttpResponse response) {
        if (ProbeHttpSupport.isHttpSuccess(response)) {
            ProbeResult result = ProbeResult.ok(
                    Messages.get("message.application_core.model.probe.impl.abstract_gateway_reachability_probe.1"));
            result.setDetail(
                    Messages.get("error.application_core.model.probe.impl.abstract_gateway_reachability_probe.1"));
            return result;
        }
        if (ProbeHttpSupport.isHttpRedirect(response)) {
            return ProbeHttpSupport.gatewayOnlyForRedirect(response);
        }
        return ProbeHttpSupport.unexpected(response);
    }
}
