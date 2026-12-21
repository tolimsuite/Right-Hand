package cn.tolim.righthand.mgt.web.controller.monitor;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.system.domain.SysOnlineUser;
import cn.tolim.righthand.application.core.system.domain.SysUserOnline;
import cn.tolim.righthand.application.core.system.service.ISysUserOnlineService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.constant.CacheConstants;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.core.domain.model.LoginUser;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.page.TableDataInfo;
import cn.tolim.righthand.support.result.AjaxResult;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/monitor/online")
public class SysUserOnlineController extends BaseController {
    @Autowired
    private ISysUserOnlineService userOnlineService;

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private cn.tolim.righthand.application.core.auth.policy.OnlineSessionPolicy onlineSessionPolicy;

    @PreAuthorize("@ss.hasPermi('monitor:online:list')")
    @GetMapping("/list")
    public TableDataInfo list(String ipaddr, String userName) {
        onlineSessionPolicy.enforceAll();
        Collection<String> keys = redisCache.keys(CacheConstants.LOGIN_TOKEN_KEY + "*");
        List<SysUserOnline> sessionList = new ArrayList<SysUserOnline>();
        long now = System.currentTimeMillis();
        for (String key : keys) {
            LoginUser user;
            try {
                user = redisCache.getCacheObject(key, LoginUser.class);
            } catch (Exception e) {
                logger.error(
                        Messages.get("log.application_core.auth.policy.online_session_policy.3", key, e.getMessage()));
                continue;
            }
            if (Objects.isNull(user) || Objects.isNull(user.getUser())) {
                redisCache.deleteObject(key);
                continue;
            }
            if (Objects.nonNull(user.getExpireTime()) && user.getExpireTime() > 0 && user.getExpireTime() < now) {
                redisCache.deleteObject(key);
                continue;
            }
            SysUserOnline online;
            if (StringUtils.isNotEmpty(ipaddr) && StringUtils.isNotEmpty(userName)) {
                online = userOnlineService.selectOnlineByInfo(ipaddr, userName, user);
            } else if (StringUtils.isNotEmpty(ipaddr)) {
                online = userOnlineService.selectOnlineByIpaddr(ipaddr, user);
            } else if (StringUtils.isNotEmpty(userName)) {
                online = userOnlineService.selectOnlineByUserName(userName, user);
            } else {
                online = userOnlineService.loginUserToUserOnline(user);
            }
            if (Objects.nonNull(online)) {
                sessionList.add(online);
            }
        }
        List<SysOnlineUser> onlineUserList = userOnlineService.groupByUser(sessionList);
        return getDataTable(onlineUserList);
    }

    @PreAuthorize("@ss.hasPermi('monitor:online:forceLogout')")
    @Log(title = "在线用户", businessType = BusinessType.FORCE)
    @DeleteMapping("/{tokenId}")
    public AjaxResult forceLogout(@PathVariable String tokenId) {
        redisCache.deleteObject(CacheConstants.LOGIN_TOKEN_KEY + tokenId);
        return success();
    }

    @PreAuthorize("@ss.hasPermi('monitor:online:forceLogout')")
    @Log(title = "在线用户", businessType = BusinessType.FORCE)
    @DeleteMapping("/user/{userId}")
    public AjaxResult forceLogoutByUser(@PathVariable Long userId) {
        Collection<String> keys = redisCache.keys(CacheConstants.LOGIN_TOKEN_KEY + "*");
        for (String key : keys) {
            LoginUser user;
            try {
                user = redisCache.getCacheObject(key, LoginUser.class);
            } catch (Exception e) {
                logger.error(
                        Messages.get("log.application_core.auth.policy.online_session_policy.3", key, e.getMessage()));
                continue;
            }
            if (Objects.nonNull(user) && Objects.equals(userId, user.getUserId())) {
                redisCache.deleteObject(key);
            }
        }
        return success();
    }
}
