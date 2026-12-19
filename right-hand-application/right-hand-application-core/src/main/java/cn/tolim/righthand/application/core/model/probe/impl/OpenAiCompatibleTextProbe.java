package cn.tolim.righthand.application.core.model.probe.impl;

import cn.tolim.righthand.application.core.media.constants.OpenAiCompatibleConstants;
import org.springframework.stereotype.Component;

@Component
public class OpenAiCompatibleTextProbe extends AbstractGatewayReachabilityProbe {

    @Override
    public String protocol() {
        return OpenAiCompatibleConstants.PROTOCOL_TEXT;
    }
}
