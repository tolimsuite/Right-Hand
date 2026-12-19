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
@TableName(value = "right_hand_comic_audit_record")
public class RightHandComicAuditRecord extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "审核对象类型")
    private String targetType;

    @Excel(name = "审核对象ID")
    private Long targetId;

    @Excel(name = "作品所属用户ID")
    private Long ownerUserId;

    @Excel(name = "审核动作")
    private Integer action;

    @Excel(name = "变更前状态")
    private Integer beforeStatus;

    @Excel(name = "变更后状态")
    private Integer afterStatus;

    @Excel(name = "审核意见/驳回原因")
    private String auditReason;

    @Excel(name = "操作人")
    private String operator;

    private String delFlag;
}
