package cn.tolim.righthand.application.core.model.probe.impl;

import cn.tolim.righthand.application.core.model.probe.ProbeResult;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;

public abstract class AbstractGatewayReachabilityProbe extends AbstractReadOnlyProbe {

    @Override
    protected String resolvePath(RightHandAiModel model, RightHandAiProvider provider) {
        return "/";
    }

    @Override
    protected ProbeResult interpret(RightHandAiModel model, RightHandAiProvider provider, ProbeHttpResponse response) {
        if (ProbeHttpSupport.isHttpSuccess(response)) {
            ProbeResult result = ProbeResult.ok("仅网关可达");
            result.setDetail("未验证密钥或模型");
            return result;
        }
        if (ProbeHttpSupport.isHttpRedirect(response)) {
            return ProbeHttpSupport.gatewayOnlyForRedirect(response);
        }
        return ProbeHttpSupport.unexpected(response);
    }
}
