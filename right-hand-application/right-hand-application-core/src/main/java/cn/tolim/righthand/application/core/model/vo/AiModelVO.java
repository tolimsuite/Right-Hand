package cn.tolim.righthand.application.core.model.vo;

import cn.tolim.righthand.application.core.billing.vo.ModelBillingDetailVO;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.io.Serializable;
import java.math.BigDecimal;
import lombok.Data;

@Data
public class AiModelVO implements Serializable {
    private static final long serialVersionUID = 1L;

    private java.util.Map<String, Object> audio;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @com.alibaba.fastjson2.annotation.JSONField(serialize = false, deserialize = false)
    private Boolean runtimeMusicSupported;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @com.alibaba.fastjson2.annotation.JSONField(serialize = false, deserialize = false)
    private java.util.Map<String, Object> runtimeMusicInputSupport;

    private Long id;

    private String modelCode;

    private java.util.List<String> legacyModelCodes;
    private java.util.List<Long> legacyModelIds;

    private String capabilityCode;

    private java.util.List<cn.tolim.righthand.application.core.platform.domain.model.ModelParameter> parameterSchema;

    private java.util.List<cn.tolim.righthand.application.core.platform.domain.model.ModelParameterRule> parameterRules;

    private java.util.List<ModelCapabilityOptionVO> availableCapabilities = new java.util.ArrayList<>();

    private String modelName;

    /** 用户端模型选择器展示的一句话简介（管理端模型备注字段）。 */
    private String description;

    @cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl
    private String modelLogo;

    private String modelType;

    private String generateMode;

    private BigDecimal costCredits;

    private Boolean isFree;

    private Integer priority;

    private String providerName;

    private String providerCode;

    @cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl
    private String providerLogo;

    private Integer imageRefine;
    private Boolean supportsTextInput;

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

    @JsonInclude(JsonInclude.Include.ALWAYS)
    private Integer maxPromptCharacters;

    @JsonInclude(JsonInclude.Include.ALWAYS)
    private Integer maxPromptCharactersCjk;

    private Integer maxReferenceImages;

    private Integer minReferenceImages;

    private String inputRequirement;

    private CapabilityVO capability;

    private ModelBillingDetailVO billing;
}
