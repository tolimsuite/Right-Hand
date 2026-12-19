package cn.tolim.righthand.application.core.agent;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum AgentScene {
    STORYBOARD_VIDEO("storyboard_video", "分镜视频生成", "video");

    private final String key;
    private final String desc;
    private final String modelType;
}
