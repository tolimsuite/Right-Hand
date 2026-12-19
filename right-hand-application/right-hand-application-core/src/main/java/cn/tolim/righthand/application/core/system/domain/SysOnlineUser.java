package cn.tolim.righthand.application.core.system.domain;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

@Data
public class SysOnlineUser {
    private Long userId;

    private String userName;

    private Integer onlineCount;

    private Long lastLoginTime;

    private List<SysUserOnline> tokens = new ArrayList<>();
}
