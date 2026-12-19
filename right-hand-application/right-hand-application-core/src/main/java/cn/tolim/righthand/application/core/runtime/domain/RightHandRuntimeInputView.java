package cn.tolim.righthand.application.core.runtime.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_runtime_input_view")
public class RightHandRuntimeInputView extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long inputRequestId;
    private Long userId;
    private String cursorQuestionId;
}
