package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(
        callSuper = true,
        exclude = {"apiKey", "apiSecret", "extraHeaders", "newApiAccessToken"})
@TableName(value = "right_hand_ai_provider")
public class RightHandAiProvider extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "服务商展示名称 (如: 字节火山引擎, OpenAI)")
    private String providerName;

    @Excel(name = "服务商唯一编码 (系统内路由标识, 如: bytedance)")
    private String providerCode;

    private String providerCategory;

    private Integer displayOrder;

    private String integrationType;

    private Boolean newApiSystemTokenEnabled;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String newApiAccessToken;

    private Long newApiUserId;

    private String newApiGroup;

    private Long newApiTokenId;

    @Excel(name = "服务商LOGO图标URL")
    @MediaUrl
    private String logoUrl;

    @Excel(name = "官方默认API基础网关地址")
    private String baseUrl;

    @Excel(name = "官方默认API秘钥 (加密存储)")
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String apiKey;

    @Excel(name = "官方扩展秘钥 (如需)")
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String apiSecret;

    @Excel(name = "任务查询路径模板")
    private String taskQuerySuffix;

    @Excel(name = "渠道状态 (0正常 1停用)")
    private String status;

    private String delFlag;

    private Boolean supportsCallback;

    private String scheduleStrategyJson;

    @Excel(name = "鉴权 header 名")
    private String authHeader;

    @Excel(name = "鉴权前缀")
    private String authPrefix;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String extraHeaders;

    private String extraBody;

    private String extraQuery;

    private String apiKeyApplyUrl;

    private String officialDocUrl;

    private String officialPriceUrl;

    private String accountOperationsJson;
}
