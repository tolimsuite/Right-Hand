package cn.tolim.righthand.application.core.system.service;

import cn.tolim.righthand.application.core.system.domain.SysOnlineUser;
import cn.tolim.righthand.application.core.system.domain.SysUserOnline;
import cn.tolim.righthand.communal.core.domain.model.LoginUser;
import java.util.List;

public interface ISysUserOnlineService {
    public SysUserOnline selectOnlineByIpaddr(String ipaddr, LoginUser user);

    public SysUserOnline selectOnlineByUserName(String userName, LoginUser user);

    public SysUserOnline selectOnlineByInfo(String ipaddr, String userName, LoginUser user);

    public SysUserOnline loginUserToUserOnline(LoginUser user);

    public List<SysOnlineUser> groupByUser(List<SysUserOnline> sessions);
}
