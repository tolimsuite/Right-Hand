package cn.tolim.righthand.application.core.businessgroup.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_business_group_member")
public class RightHandBusinessGroupMember extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long groupId;
    private String memberType;
    private Long memberId;
    private Integer sortOrder;
    private String delFlag;
}
