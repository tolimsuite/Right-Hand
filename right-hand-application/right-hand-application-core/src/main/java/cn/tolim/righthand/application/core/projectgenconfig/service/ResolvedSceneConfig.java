package cn.tolim.righthand.application.core.projectgenconfig.service;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ResolvedSceneConfig {
    private String sceneCode;

    private String agentCode;

    private String modelCode;

    private String resolution;

    private String aspectRatio;
}
