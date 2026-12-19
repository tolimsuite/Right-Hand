package cn.tolim.righthand.application.core.platform.domain.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.io.Serializable;
import java.util.Date;
import lombok.Data;

@Data
public class RightHandPublishWhitelistVo implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;

    private Long userId;

    private String nickName;

    private String email;

    private String phonenumber;

    @MediaUrl
    private String avatar;

    private String remark;

    private String createBy;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
