package cn.tolim.righthand.task.media;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.Map;

public record MediaTaskSubmission(Id canvasId, String capability, String prompt, String modelId,
                                  Map<String, Object> options, boolean async) {

    public MediaTaskSubmission {
        Validate.notNull(canvasId, "canvasId");
        Validate.notBlank(capability, "capability");
        Validate.notBlank(prompt, "prompt");
    }
}
