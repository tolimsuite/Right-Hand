package cn.tolim.righthand.application.core.model.probe.impl;

import org.springframework.stereotype.Component;

@Component
public class AgnesImageProbe extends AbstractGatewayReachabilityProbe {

    @Override
    public String protocol() {
        return "agnes-image";
    }
}
