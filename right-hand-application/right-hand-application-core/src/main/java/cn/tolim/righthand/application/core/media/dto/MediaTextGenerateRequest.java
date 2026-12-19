package cn.tolim.righthand.application.core.media.dto;

import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import com.alibaba.fastjson2.annotation.JSONField;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import lombok.Data;

@Data
public class MediaTextGenerateRequest {

    private String modelName;

    private String capabilityCode;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private String businessFuncCode;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private String invocationIdentity;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @JSONField(serialize = false, deserialize = false)
    private String assistantNativeToolBindingsJson;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @JSONField(serialize = false, deserialize = false)
    private transient BillingBudgetContext billingBudgetContext;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private Integer inputImageTokenEstimate;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private boolean strictModelSelection;

    private Long projectId;

    private Long episodeId;

    private String prompt;

    private List<TextMessageItem> messages;

    private Map<String, Object> options;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @JSONField(serialize = false, deserialize = false)
    private transient String openAiOwnedPreviousResponseId;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @JSONField(serialize = false, deserialize = false)
    private transient String openAiContinuationKey;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @JSONField(serialize = false, deserialize = false)
    private transient Integer openAiPriorContextTokens;

    private Long bizTaskId;

    private String bizTaskType;

    private Long userId;

    private Boolean billingExempt;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @com.alibaba.fastjson2.annotation.JSONField(serialize = false, deserialize = false)
    private BigDecimal authorizedPreHoldCap;

    private Boolean stream;

    private Boolean requireNativeNonStream;

    private Boolean reasoningEnabled;

    private String reasoningLevel;

    private Integer reasoningBudgetTokens;

    private Boolean includeReasoning;

    @Deprecated
    private Boolean preferNonStream;

    private String taskPromptDigest;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String callId;

    private String billingAttemptId;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String callIdentity;

    @Data
    public static class TextMessageItem {

        private String role;

        private Boolean prefix;

        private String content;

        private List<TextContentPart> parts;

        private List<TextToolCall> toolCalls;

        private String toolCallId;

        @lombok.ToString.Exclude
        private String reasoningContent;

        @lombok.ToString.Exclude
        private List<TextThinkingBlock> thinkingBlocks;

        private String responseId;

        @lombok.ToString.Exclude
        private List<Map<String, Object>> responseItems;

        private Boolean toolError;
    }

    @Data
    public static class TextToolCall {
        private String id;
        private String name;
        private String arguments;
    }

    @Data
    public static class TextThinkingBlock {
        private String type;

        @lombok.ToString.Exclude
        private String thinking;

        @lombok.ToString.Exclude
        private String signature;

        @lombok.ToString.Exclude
        private String data;
    }

    @Data
    public static class TextContentPart {

        private String type;

        private String text;

        private String url;

        private String mimeType;

        private String detail;

        private String mediaResolution;

        private Double fps;

        private Double durationSeconds;

        private Long sizeBytes;

        private Integer pageCount;

        private Integer width;

        private Integer height;
    }
}
