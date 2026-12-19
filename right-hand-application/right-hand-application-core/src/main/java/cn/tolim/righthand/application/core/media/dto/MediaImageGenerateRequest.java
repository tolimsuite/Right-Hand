package cn.tolim.righthand.application.core.media.dto;

import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import com.alibaba.fastjson2.annotation.JSONField;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;
import lombok.Data;

@Data
public class MediaImageGenerateRequest {

    private String modelName;

    private String capabilityCode;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private String businessFuncCode;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private String invocationIdentity;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @JSONField(serialize = false, deserialize = false)
    private transient BillingBudgetContext billingBudgetContext;

    private Long projectId;

    private Long episodeId;

    private String prompt;

    private String taskPromptDigest;

    private String size;

    private String negativePrompt;

    private String referenceImageUrl;

    private String maskImageUrl;

    private String maskEncoding;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private AuthorizedImageAssetSnapshot authorizedReferenceImage;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private AuthorizedImageAssetSnapshot authorizedMaskImage;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @JSONField(serialize = false, deserialize = false)
    private transient Map<String, String> managedReferenceImages;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @JSONField(serialize = false, deserialize = false)
    @lombok.ToString.Exclude
    private transient java.util.List<String> storedReferenceImages;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @JSONField(serialize = false, deserialize = false)
    @lombok.ToString.Exclude
    private transient Map<String, AuthorizedImageAssetSnapshot> deliveryAuthorizedReferenceImages;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @lombok.ToString.Exclude
    private Map<String, AuthorizedImageAssetSnapshot> authorizedReferenceImages;

    private Integer targetWidth;
    private Integer targetHeight;
    private Integer sourceX;
    private Integer sourceY;

    private Integer brightness;
    private Integer colorTemperature;
    private Integer keyLightAzimuth;
    private Integer keyLightElevation;
    private Boolean rimLightEnabled;
    private Integer rimLightAzimuth;
    private Integer rimLightElevation;

    private Map<String, Object> options;

    private Long recordId;

    private String category;

    private Integer expectedImageCount;

    private Long bizTaskId;

    private String bizTaskType;

    private Long userId;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String callId;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String callIdentity;
}
