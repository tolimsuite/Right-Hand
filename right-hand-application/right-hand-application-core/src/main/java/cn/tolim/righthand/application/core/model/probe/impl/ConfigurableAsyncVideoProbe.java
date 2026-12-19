package cn.tolim.righthand.application.core.model.probe.impl;

import cn.tolim.righthand.application.core.media.constants.ConfigurableAsyncMediaConstants;
import org.springframework.stereotype.Component;

@Component
public class ConfigurableAsyncVideoProbe extends AbstractConfigurableAsyncMediaProbe {

    @Override
    public String protocol() {
        return ConfigurableAsyncMediaConstants.PROTOCOL_VIDEO;
    }

    @Override
    protected String[] knownSubmitEndings() {
        return new String[] {"/v1/videos"};
    }
}
