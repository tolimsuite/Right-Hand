package cn.tolim.righthand.application.core.model.probe.impl;

import cn.tolim.righthand.application.core.media.constants.ViduConstants;
import org.springframework.stereotype.Component;

@Component
public class ViduImageProbe extends AbstractViduProbe {

    @Override
    public String protocol() {
        return ViduConstants.PROTOCOL_IMAGE;
    }
}
