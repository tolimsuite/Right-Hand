package cn.tolim.righthand.application.core.notification.domain;

import java.util.Date;
import lombok.Data;

@Data
public class NotificationRecipientRow {
    private Long userId;
    private String userName;
    private String nickName;
    private String avatar;
    private String status;
    private Date createTime;
}
