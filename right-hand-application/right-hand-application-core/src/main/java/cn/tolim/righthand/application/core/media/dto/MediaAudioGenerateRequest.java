package cn.tolim.righthand.application.core.media.dto;

import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import com.alibaba.fastjson2.annotation.JSONField;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;
import lombok.Data;

@Data
public class MediaAudioGenerateRequest {

    @com.fasterxml.jackson.annotation.JsonIgnore
    private String expectedModelConfigurationHash;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private String trustedReferenceSampleUrl;

    private String modelName;

    private String capabilityCode;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private String businessFuncCode;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private String invocationIdentity;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @JSONField(serialize = false, deserialize = false)
    private transient Map<String, Object> verifiedAudioBillingInput;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private Map<String, String> stagedAudioInputs;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private String officialIdempotencyKey;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private String officialInputDigest;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @JSONField(serialize = false, deserialize = false)
    private transient BillingBudgetContext billingBudgetContext;

    private Long projectId;

    private Long episodeId;

    private String ttsText;

    private String voiceCode;

    private String language;

    private String emotion;

    private Integer emotionScale;

    private Integer speechRate;

    private Integer loudnessRate;

    private Integer pitch;

    private String audioFormat;

    private Integer sampleRate;

    private Boolean enableTimestamp;

    private Map<String, Object> options;

    private Long bizTaskId;

    private String bizTaskType;

    private Long parentTaskId;

    private Long recordId;

    private String category;

    private Long userId;

    private boolean previewMode;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String callId;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String callIdentity;
}
