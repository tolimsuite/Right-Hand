package cn.tolim.righthand.task.submission;

import cn.tolim.righthand.communal.id.Id;

import java.util.Map;

public record TaskSubmission(Id canvasId, long canvasVersion, String prompt, String providerId, String modelId,
                             Map<String, Object> options) {
}
