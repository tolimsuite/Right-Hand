package cn.tolim.righthand.application.core.user.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AdminUserCreateVO {

    private Long userId;

    private String account;

    private String accountType;
}
