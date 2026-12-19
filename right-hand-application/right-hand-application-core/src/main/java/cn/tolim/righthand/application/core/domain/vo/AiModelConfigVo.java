package cn.tolim.righthand.application.core.domain.vo;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import lombok.Data;

@Data
public class AiModelConfigVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long id;

    private String capabilityCode;

    private String bindingCode;
    private java.util.List<cn.tolim.righthand.application.core.platform.domain.model.ModelProtocolBinding.FieldMapping>
            requestMappings;

    private Long configVersion;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition resolvedDefinition;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @lombok.ToString.Exclude
    private java.util.List<cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition>
            resolvedCapabilities;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @lombok.ToString.Exclude
    private java.util.Map<String, Object> invocationBaseline;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @com.alibaba.fastjson2.annotation.JSONField(serialize = false, deserialize = false)
    @lombok.ToString.Exclude
    @lombok.EqualsAndHashCode.Exclude
    private transient java.util.function.BiConsumer<
                    AiModelConfigVo, cn.tolim.righthand.application.core.platform.domain.model.ModelProtocolBinding>
            invocationConnection;

    private String businessDefaultsJson;
    private String businessFuncCode;

    private Long providerId;

    private Integer credentialVersion;

    private Long dedicatedConnectionRevision;

    private Long officialRelayCredentialId;
    private Long officialRelayProviderId;
    private String officialRelayUpstream;

    private String modelCode;

    private String realModelCode;

    private String modelName;

    private String modelType;

    private String generateMode;

    private BigDecimal costCredits;

    private BigDecimal billingMultiplier;

    private String billingMode;

    private String billingRuleJson;

    private Integer billingVersion;

    private Boolean isFree;

    private String apiVersion;

    private String apiSuffix;

    private String protocol;

    private String invocationMode;

    private String heartRouteKey;

    private Integer priority;

    private Integer imageRefine;
    private String baseUrl;

    @lombok.ToString.Exclude
    private String apiKey;

    @lombok.ToString.Exclude
    private String apiSecret;

    private String taskQuerySuffix;

    private String providerCode;

    private String providerName;
    private String scheduleStrategyJson;

    private Boolean supportsCallback;

    private String providerScheduleStrategyJson;
    private Boolean supportsTextInput;

    private Boolean supportsSystemPrompt;

    private Boolean supportsImageInput;

    private Boolean supportsMultiImageInput;

    private Integer maxOutputCount;

    private Integer defaultOutputCount;

    private Boolean supportsAspectRatio;

    private Boolean supportsSizePreset;

    private Boolean supportsDuration;

    private Boolean supportsFirstFrame;

    private Boolean supportsLastFrame;

    private String defaultSizeCode;

    private String defaultAspectRatio;

    private Integer defaultDurationSeconds;

    private String capabilityJson;

    private String paramMappingJson;
    private String authHeader;

    private String authPrefix;

    private String extraHeadersJson;

    private String extraBodyJson;

    private String extraQueryJson;

    private String modelExtraBodyJson;
}
