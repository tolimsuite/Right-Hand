package cn.tolim.righthand.application.core.notification.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.util.Date;
import lombok.Data;

@Data
@TableName("right_hand_notification_operation")
public class RightHandNotificationOperation {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long operatorId;
    private String actionType;
    private String clientRequestId;
    private String requestHash;
    private Long notificationId;
    private Long responseVersion;
    private Date createTime;
    private Date completeTime;
}
