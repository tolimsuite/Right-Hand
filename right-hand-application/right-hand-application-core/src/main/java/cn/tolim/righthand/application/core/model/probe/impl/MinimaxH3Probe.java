package cn.tolim.righthand.application.core.model.probe.impl;

import org.springframework.stereotype.Component;

@Component
public class MinimaxH3Probe extends MinimaxProbe {

    @Override
    public String providerCode() {
        return "minimax_h3";
    }
}
