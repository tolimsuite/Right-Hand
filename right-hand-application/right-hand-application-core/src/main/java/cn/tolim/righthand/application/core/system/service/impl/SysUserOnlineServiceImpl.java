package cn.tolim.righthand.application.core.system.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.tolim.righthand.application.core.system.domain.SysOnlineUser;
import cn.tolim.righthand.application.core.system.domain.SysUserOnline;
import cn.tolim.righthand.application.core.system.service.ISysUserOnlineService;
import cn.tolim.righthand.communal.core.domain.model.LoginUser;
import cn.tolim.righthand.communal.utils.StringUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;

@Service
public class SysUserOnlineServiceImpl implements ISysUserOnlineService {
    @Override
    public SysUserOnline selectOnlineByIpaddr(String ipaddr, LoginUser user) {
        if (StringUtils.equals(ipaddr, user.getIpaddr())) {
            return loginUserToUserOnline(user);
        }
        return null;
    }

    @Override
    public SysUserOnline selectOnlineByUserName(String userName, LoginUser user) {
        if (StringUtils.equals(userName, user.getUsername())) {
            return loginUserToUserOnline(user);
        }
        return null;
    }

    @Override
    public SysUserOnline selectOnlineByInfo(String ipaddr, String userName, LoginUser user) {
        if (StringUtils.equals(ipaddr, user.getIpaddr()) && StringUtils.equals(userName, user.getUsername())) {
            return loginUserToUserOnline(user);
        }
        return null;
    }

    @Override
    public SysUserOnline loginUserToUserOnline(LoginUser user) {
        if (StringUtils.isNull(user) || StringUtils.isNull(user.getUser())) {
            return null;
        }
        SysUserOnline sysUserOnline = new SysUserOnline();
        sysUserOnline.setTokenId(user.getToken());
        sysUserOnline.setUserId(user.getUserId());
        sysUserOnline.setUserName(user.getUsername());
        sysUserOnline.setIpaddr(user.getIpaddr());
        sysUserOnline.setLoginLocation(user.getLoginLocation());
        sysUserOnline.setBrowser(user.getBrowser());
        sysUserOnline.setOs(user.getOs());
        sysUserOnline.setLoginTime(user.getLoginTime());
        sysUserOnline.setExpireTime(user.getExpireTime());
        return sysUserOnline;
    }

    @Override
    public List<SysOnlineUser> groupByUser(List<SysUserOnline> sessions) {
        List<SysOnlineUser> result = new ArrayList<>();
        if (CollectionUtil.isEmpty(sessions)) {
            return result;
        }
        Map<Long, SysOnlineUser> userMap = new LinkedHashMap<>();
        for (SysUserOnline session : sessions) {
            if (Objects.isNull(session)) {
                continue;
            }
            Long userId = Objects.isNull(session.getUserId()) ? -1L : session.getUserId();
            SysOnlineUser onlineUser = userMap.computeIfAbsent(userId, key -> {
                SysOnlineUser newUser = new SysOnlineUser();
                newUser.setUserId(session.getUserId());
                newUser.setUserName(session.getUserName());
                return newUser;
            });
            onlineUser.getTokens().add(session);
        }
        for (SysOnlineUser onlineUser : userMap.values()) {
            List<SysUserOnline> tokens = onlineUser.getTokens();
            tokens.sort(
                    Comparator.comparing(SysUserOnline::getLoginTime, Comparator.nullsLast(Comparator.reverseOrder())));
            onlineUser.setOnlineCount(tokens.size());
            onlineUser.setLastLoginTime(tokens.get(0).getLoginTime());
            result.add(onlineUser);
        }
        result.sort(
                Comparator.comparing(SysOnlineUser::getLastLoginTime, Comparator.nullsLast(Comparator.reverseOrder())));
        return result;
    }
}
