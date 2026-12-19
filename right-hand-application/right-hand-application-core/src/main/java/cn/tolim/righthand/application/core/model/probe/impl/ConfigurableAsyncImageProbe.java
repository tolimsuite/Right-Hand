package cn.tolim.righthand.application.core.model.probe.impl;

import cn.tolim.righthand.application.core.media.constants.ConfigurableAsyncMediaConstants;
import org.springframework.stereotype.Component;

@Component
public class ConfigurableAsyncImageProbe extends AbstractConfigurableAsyncMediaProbe {

    @Override
    public String protocol() {
        return ConfigurableAsyncMediaConstants.PROTOCOL_IMAGE;
    }

    @Override
    protected String[] knownSubmitEndings() {
        return new String[] {"/v1/images/{operation}/tasks", "/v1/images/generations/tasks", "/v1/images/edits/tasks"};
    }
}
