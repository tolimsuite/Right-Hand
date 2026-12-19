package cn.tolim.righthand.application.core.notification.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("right_hand_notification_sequence")
public class RightHandNotificationSequence {
    @TableId
    private Integer id;

    private Long publishSeq;
    private Long visibilityRevision;
}
