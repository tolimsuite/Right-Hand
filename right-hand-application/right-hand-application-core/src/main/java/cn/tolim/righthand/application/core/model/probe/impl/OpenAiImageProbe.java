package cn.tolim.righthand.application.core.model.probe.impl;

import org.springframework.stereotype.Component;

@Component
public class OpenAiImageProbe extends AbstractGatewayReachabilityProbe {

    @Override
    public String protocol() {
        return "openai-image";
    }
}
