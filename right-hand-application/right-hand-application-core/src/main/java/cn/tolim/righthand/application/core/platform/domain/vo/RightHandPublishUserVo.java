package cn.tolim.righthand.application.core.platform.domain.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import java.io.Serializable;
import lombok.Data;

@Data
public class RightHandPublishUserVo implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long userId;

    private String nickName;

    private String email;

    private String phonenumber;

    @MediaUrl
    private String avatar;

    private Integer publishEnabled;

    private Boolean inWhitelist;
}
