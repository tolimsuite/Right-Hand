package cn.tolim.righthand.application.core.notification.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.util.Date;
import lombok.Data;

@Data
@TableName("right_hand_notification_user_state")
public class RightHandNotificationUserState {
    @TableId
    private Long userId;

    private Long readAllPublishSeq;
    private Date readAllTime;
    private Long readRevision;
    private Date updateTime;
}
