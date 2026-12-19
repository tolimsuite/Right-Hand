package cn.tolim.righthand.application.core.generation.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class GenerationResponse {
    private Object sessionId;
    private Object messageId;
    private GenerationTaskView task;
}
