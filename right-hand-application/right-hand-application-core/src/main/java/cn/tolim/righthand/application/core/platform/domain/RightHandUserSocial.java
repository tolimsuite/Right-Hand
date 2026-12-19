package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName(value = "right_hand_user_social")
public class RightHandUserSocial extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "用户ID")
    private Long userId;

    @Excel(name = "平台类型")
    private String platformSource;

    @Excel(name = "三方平台唯一标识")
    private String openid;

    @Excel(name = "三方平台全平台唯一标识 (如微信的unionid)")
    private String unionid;

    @Excel(name = "三方平台返回的原始数据报文")
    private String rawData;

    private String delFlag;
}
