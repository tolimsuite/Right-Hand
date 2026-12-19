package cn.tolim.righthand.application.core.platform.domain.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.util.Date;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserInfoVO {

    private Long userId;

    private String userName;

    private String nickName;

    @MediaUrl
    private String avatar;

    private String phonenumber;

    private String email;
    private BigDecimal balance;

    private BigDecimal frozenBalance;

    private String memberLevel;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date memberExpireTime;

    private BigDecimal totalConsumption;

    private Boolean wechatNotifyEnabled;
}
