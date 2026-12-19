package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_provider_balance_recipient")
public class ProviderBalanceRecipient extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String recipientName;
    private String channel;

    @JsonIgnore
    private String targetValue;

    private String targetHash;
    private String displayValue;
    private String wechatNickname;
    private Integer enabled;
    private Integer dailyReportEnabled;
    private String providerIds;
}
