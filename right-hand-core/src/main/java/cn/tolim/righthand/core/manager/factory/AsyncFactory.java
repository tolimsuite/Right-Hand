package cn.tolim.righthand.core.manager.factory;

import cn.tolim.righthand.communal.constant.Constants;
import cn.tolim.righthand.communal.utils.LogUtils;
import cn.tolim.righthand.communal.utils.ServletUtils;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.communal.utils.http.UserAgentUtils;
import cn.tolim.righthand.communal.utils.ip.AddressUtils;
import cn.tolim.righthand.communal.utils.ip.IpUtils;
import cn.tolim.righthand.communal.utils.spring.SpringUtils;
import cn.tolim.righthand.core.domain.SysLogininfor;
import cn.tolim.righthand.core.domain.SysOperLog;
import cn.tolim.righthand.core.service.ISysLogininforService;
import cn.tolim.righthand.core.service.ISysOperLogService;
import java.util.TimerTask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AsyncFactory {
    private static final Logger sys_user_logger = LoggerFactory.getLogger("sys-user");

    public static TimerTask recordLogininfor(
            final String username, final String status, final String message, final Object... args) {
        return recordLogininfor((Long) null, username, status, message, args);
    }

    public static TimerTask recordLogininfor(
            final Long userId, final String username, final String status, final String message, final Object... args) {
        final String userAgent = ServletUtils.getRequest().getHeader("User-Agent");
        final String ip = IpUtils.getIpAddr();
        return new TimerTask() {
            @Override
            public void run() {
                String address = AddressUtils.getRealAddressByIP(ip);
                StringBuilder s = new StringBuilder();
                s.append(LogUtils.getBlock(ip));
                s.append(address);
                s.append(LogUtils.getBlock(username));
                s.append(LogUtils.getBlock(status));
                s.append(LogUtils.getBlock(message));
                sys_user_logger.info(s.toString(), args);
                String os = UserAgentUtils.getOperatingSystem(userAgent);
                String browser = UserAgentUtils.getBrowser(userAgent);
                SysLogininfor logininfor = new SysLogininfor();
                logininfor.setUserId(userId);
                logininfor.setUserName(username);
                logininfor.setIpaddr(ip);
                logininfor.setLoginLocation(address);
                logininfor.setBrowser(browser);
                logininfor.setOs(os);
                logininfor.setMsg(message);
                if (StringUtils.equalsAny(status, Constants.LOGIN_SUCCESS, Constants.LOGOUT, Constants.REGISTER)) {
                    logininfor.setStatus(Constants.SUCCESS);
                } else if (Constants.LOGIN_FAIL.equals(status)) {
                    logininfor.setStatus(Constants.FAIL);
                }
                SpringUtils.getBean(ISysLogininforService.class).insertLogininfor(logininfor);
            }
        };
    }

    public static TimerTask recordOper(final SysOperLog operLog) {
        return new TimerTask() {
            @Override
            public void run() {
                operLog.setOperLocation(AddressUtils.getRealAddressByIP(operLog.getOperIp()));
                SpringUtils.getBean(ISysOperLogService.class).insertOperlog(operLog);
            }
        };
    }
}
