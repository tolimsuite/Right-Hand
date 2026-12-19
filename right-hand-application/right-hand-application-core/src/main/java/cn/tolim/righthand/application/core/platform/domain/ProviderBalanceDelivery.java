package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.Date;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_provider_balance_delivery")
public class ProviderBalanceDelivery extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long incidentId;
    private Long providerId;
    private Long recipientId;
    private String channel;
    private String deliveryType;
    private String status;

    @JsonIgnore
    private String dedupKey;

    private String messageId;
    private String errorMessage;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date attemptedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date succeededAt;
}
