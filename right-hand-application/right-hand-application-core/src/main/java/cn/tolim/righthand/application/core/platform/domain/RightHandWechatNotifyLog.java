package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.io.Serializable;
import java.util.Date;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName("right_hand_wechat_notify_log")
public class RightHandWechatNotifyLog extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String openid;

    private String eventType;

    private String bizType;

    private Long bizId;

    private Long taskId;

    private String status;

    private String templateId;

    private String clientMsgId;

    private String requestJson;

    private String responseJson;

    private Integer errcode;

    private String errmsg;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date sendTime;

    private String delFlag;
}
