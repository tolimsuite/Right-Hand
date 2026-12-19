package cn.tolim.righthand.application.core.assistant.service;

import com.alibaba.fastjson2.JSONObject;

public interface AssistantToolObservationProjector {
    boolean supports(String toolCode);

    JSONObject project(Input input);

    record Input(
            Long userId,
            Long runId,
            Long stepId,
            String stableStepId,
            String toolCode,
            String contractVersion,
            String schemaDigest,
            String argumentsJson,
            String outputJson,
            int maxUtf8Bytes) {}
}
