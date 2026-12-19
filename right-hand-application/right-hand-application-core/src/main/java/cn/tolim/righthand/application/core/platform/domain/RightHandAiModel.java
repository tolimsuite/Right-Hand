package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.math.BigDecimal;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true, exclude = "dedicatedApiKey")
@TableName(value = "right_hand_ai_model")
public class RightHandAiModel extends BaseEntity implements Serializable {
    @TableField(exist = false)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private java.util.List<RightHandAiModelAlias> legacyAliases;

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "所属服务商ID (关联 right_hand_ai_provider.id)")
    private Long providerId;

    private Boolean dedicatedConnectionEnabled;

    @com.fasterxml.jackson.annotation.JsonProperty(
            access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private Long dedicatedConnectionRevision;

    @TableField(exist = false)
    private String dedicatedBaseUrl;

    @TableField(exist = false)
    @com.fasterxml.jackson.annotation.JsonProperty(
            access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
    @com.alibaba.fastjson2.annotation.JSONField(serialize = false)
    private String dedicatedApiKey;

    @Excel(name = "模型真实调用代码 (如: gpt-4o, seedance-v2)")
    private String modelCode;

    @Excel(name = "真实上游模型名 (如: gpt-4o, 为空则用模型代码)")
    private String realModelCode;

    @Excel(name = "前端展示名称")
    private String modelName;

    @Excel(name = "模型LOGO")
    @MediaUrl
    private String logoUrl;

    @Excel(name = "模型分类 (image生图, video生视频, audio配音)")
    private String modelType;

    @Excel(
            name =
                    "生成模式 (text/text_to_image/image_to_image/image_edit/image_upscale/text_to_video/image_to_video/video_to_video/audio)")
    private String generateMode;

    @Excel(name = "特定路由后缀 (可选)")
    private String apiVersion;

    @Excel(name = "官方原价（元）")
    private BigDecimal costCredits;

    @Excel(name = "模型级计费倍率(1.00=不加价,1.10=加价10%,0.80=8折)")
    private BigDecimal billingMultiplier;

    private String billingMode;

    private String billingRuleJson;

    private Integer billingVersion;

    private Long configVersion;

    private Boolean isFree;

    @Excel(name = "模型接口路径")
    private String apiSuffix;

    private String protocol;

    @Excel(name = "模型优先级(值越大优先级越高)")
    private Integer priority;

    @Excel(name = "状态 (0正常 1停用)")
    private String status;

    private String delFlag;

    private String scheduleStrategyJson;

    @Excel(name = "调用方式 (DIRECT 直连 / HEART Heart 网关)")
    private String invocationMode;

    @Excel(name = "Heart 模型路由键")
    private String heartRouteKey;

    @TableField(exist = false)
    private Integer imageRefine;

    @TableField(exist = false)
    private Boolean supportsTextInput;

    @TableField(exist = false)
    private Boolean supportsSystemPrompt;

    @TableField(exist = false)
    private Boolean supportsImageInput;

    @TableField(exist = false)
    private Boolean supportsMultiImageInput;

    @TableField(exist = false)
    private Integer maxOutputCount;

    @TableField(exist = false)
    private Integer defaultOutputCount;

    @TableField(exist = false)
    private Boolean supportsAspectRatio;

    @TableField(exist = false)
    private Boolean supportsSizePreset;

    @TableField(exist = false)
    private Boolean supportsDuration;

    @TableField(exist = false)
    private Boolean supportsFirstFrame;

    @TableField(exist = false)
    private Boolean supportsLastFrame;

    @TableField(exist = false)
    private String defaultSizeCode;

    @TableField(exist = false)
    private String defaultAspectRatio;

    @TableField(exist = false)
    private Integer defaultDurationSeconds;

    @TableField(exist = false)
    private String capabilityJson;

    @TableField(exist = false)
    private String paramMappingJson;

    private String extraBody;

    private String officialPriceUrl;

    @TableField(exist = false)
    private String inputRequirement;

    @TableField(exist = false)
    private java.util.List<cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition>
            capabilities;

    @TableField(exist = false)
    private Boolean structuredCapabilities;

    @TableField(exist = false)
    private java.util.List<RightHandAiBusinessModelBinding> businessBindings;

    @TableField(exist = false)
    private String selectedCapabilityCode;
}
