package cn.tolim.righthand.application.core.platform.domain.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.util.Date;
import lombok.Data;

@Data
public class RightHandUserProfileVo {
    private Long id;

    private Long userId;

    private BigDecimal balance;

    private BigDecimal frozenBalance;

    private String memberLevel;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date memberExpireTime;

    private BigDecimal totalConsumption;

    private String remark;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;

    private String userName;

    private String nickName;

    @MediaUrl
    private String avatar;

    private String phonenumber;

    private String email;

    private String sex;

    private String status;

    private String loginIp;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date loginDate;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date registerTime;
}
