package cn.tolim.righthand.application.core.media.dto;

import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import com.alibaba.fastjson2.annotation.JSONField;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;
import lombok.Data;

@Data
public class MediaVideoGenerateRequest {

    private String modelName;

    private String capabilityCode;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private String businessFuncCode;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private String invocationIdentity;

    @JsonIgnore
    @JSONField(serialize = false, deserialize = false)
    private transient BillingBudgetContext billingBudgetContext;

    @JsonIgnore
    private String providerIdempotencyKey;

    private Long projectId;

    private Long episodeId;

    private String prompt;

    private String taskPromptDigest;

    private String imageUrl;

    @JsonIgnore
    @JSONField(serialize = false, deserialize = false)
    private transient Map<String, AuthorizedImageAssetSnapshot> quoteReferenceImages;

    private Integer durationSeconds;

    @JsonIgnore
    @com.alibaba.fastjson2.annotation.JSONField(serialize = false, deserialize = false)
    private transient Integer miniMaxRegenerationInputSeconds;

    @JsonIgnore
    @com.alibaba.fastjson2.annotation.JSONField(serialize = false, deserialize = false)
    private transient Integer miniMaxRegenerationInputImages;

    @JsonIgnore
    @com.alibaba.fastjson2.annotation.JSONField(serialize = false, deserialize = false)
    private transient Map<String, Object> miniMaxRegenerationBody;

    private String aspectRatio;

    private Map<String, Object> options;

    private Boolean audio;

    private Boolean bgm;

    private String audioType;

    private String voiceId;

    private List<ReferenceAudioInput> referenceAudios;

    private List<Long> referenceVideoRecordIds;

    @JsonIgnore
    private Long workspaceId;

    @JsonIgnore
    private List<Long> referenceVideoResourceIds;

    @JsonIgnore
    private Long backgroundImageResourceId;

    public List<Long> sourceVideoIds() {
        return referenceVideoResourceIds != null && !referenceVideoResourceIds.isEmpty()
                ? referenceVideoResourceIds
                : referenceVideoRecordIds;
    }

    @JsonIgnore
    private List<ReferenceVideoInput> resolvedReferenceVideos;

    private Long recordId;

    private String category;

    private Long bizTaskId;

    private String bizTaskType;

    private Long parentTaskId;

    private Long userId;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String callId;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String callIdentity;
}
