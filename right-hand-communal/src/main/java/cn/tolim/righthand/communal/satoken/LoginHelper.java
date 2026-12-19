package cn.tolim.righthand.communal.satoken;

import cn.tolim.righthand.communal.core.domain.model.LoginUser;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class LoginHelper {

    private LoginHelper() {}

    public static boolean isLogin() {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            return authentication != null
                    && authentication.isAuthenticated()
                    && authentication.getPrincipal() instanceof LoginUser;
        } catch (Exception e) {
            return false;
        }
    }

    public static Long getUserId() {
        try {
            return SecurityUtils.getUserId();
        } catch (Exception e) {
            return null;
        }
    }

    public static LoginUser getLoginUser() {
        return SecurityUtils.getLoginUser();
    }
}
