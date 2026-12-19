package cn.tolim.righthand.application.core.runtime.assistant;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import lombok.Data;

@Data
public class AssistantLoopModelResult {
    private Long mediaTaskId;
    private String status;
    private String resultJson;
    private String resultDigest;
    private Long runId;
    private Long observedRunRevision;
    private Long observedPlanRevision;
    private String nativeToolBindingsJson;
    private MediaTextGenerateRequest.TextMessageItem toolMessage;

    public static String persistedTextDigest(String value) {
        return SecureUtil.sha256(StrUtil.nullToEmpty(value));
    }
}
