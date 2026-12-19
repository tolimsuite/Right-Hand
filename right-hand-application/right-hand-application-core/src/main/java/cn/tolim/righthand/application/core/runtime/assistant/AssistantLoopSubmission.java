package cn.tolim.righthand.application.core.runtime.assistant;

import lombok.Data;

@Data
public class AssistantLoopSubmission {
    private String protocolVersion;
    private String operationKind;
    private String systemPrompt;
    private String modelConfigJson;
    private String inputSchemaJson;
    private String requestJson;
    private String outputSchemaJson;
    private String nativeToolsJson;
    private String nativeToolBindingsJson;
}
