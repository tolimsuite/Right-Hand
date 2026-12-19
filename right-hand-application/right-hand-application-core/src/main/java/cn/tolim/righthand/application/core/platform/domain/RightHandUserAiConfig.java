package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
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
        exclude = {"customApiKey", "customApiSecret"})
@TableName(value = "right_hand_user_ai_config")
public class RightHandUserAiConfig extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "所属用户ID")
    private Long userId;

    @Excel(name = "要覆盖的服务商ID (关联 right_hand_ai_provider.id)")
    private Long providerId;

    @Excel(name = "用户自定义代理网关 (为空则走官方网关)")
    private String customBaseUrl;

    @Excel(name = "用户自带API秘钥 (加密存储)")
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String customApiKey;

    @Excel(name = "用户自带扩展秘钥 (如需)")
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String customApiSecret;

    @Excel(name = "是否启用自带配置 (0启用 1停用)")
    private String isEnable;

    private String delFlag;
}
