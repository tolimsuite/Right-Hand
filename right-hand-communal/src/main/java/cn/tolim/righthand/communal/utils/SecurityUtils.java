package cn.tolim.righthand.communal.utils;

import cn.tolim.righthand.communal.constant.Constants;
import cn.tolim.righthand.communal.core.domain.entity.SysRole;
import cn.tolim.righthand.communal.core.domain.entity.SysUser;
import cn.tolim.righthand.communal.core.domain.model.LoginUser;
import cn.tolim.righthand.support.constant.HttpStatus;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.util.PatternMatchUtils;

public class SecurityUtils {
    private static final Long C_SIDE_DEFAULT_ROLE_ID = 2L;

    public static Long getUserId() {
        try {
            return getLoginUser().getUserId();
        } catch (Exception e) {
            throw new ServiceException(Messages.get("error.communal.utils.security_utils.1"), HttpStatus.UNAUTHORIZED);
        }
    }

    public static String getUsername() {
        try {
            return getLoginUser().getUsername();
        } catch (Exception e) {
            throw new ServiceException(Messages.get("error.communal.utils.security_utils.2"), HttpStatus.UNAUTHORIZED);
        }
    }

    public static LoginUser getLoginUser() {
        try {
            return (LoginUser) getAuthentication().getPrincipal();
        } catch (Exception e) {
            throw new ServiceException(Messages.get("error.communal.utils.security_utils.3"), HttpStatus.UNAUTHORIZED);
        }
    }

    public static Authentication getAuthentication() {
        return SecurityContextHolder.getContext().getAuthentication();
    }

    public static String encryptPassword(String password) {
        BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        return passwordEncoder.encode(password);
    }

    public static boolean matchesPassword(String rawPassword, String encodedPassword) {
        BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        return passwordEncoder.matches(rawPassword, encodedPassword);
    }

    public static boolean isAdmin() {
        try {
            LoginUser loginUser = getLoginUser();
            return loginUser != null
                    && loginUser.getUser() != null
                    && loginUser.getUser().isAdmin();
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isAdmin(Long userId) {
        try {
            LoginUser loginUser = getLoginUser();
            return loginUser != null
                    && Objects.equals(loginUser.getUserId(), userId)
                    && loginUser.getUser() != null
                    && loginUser.getUser().isAdmin();
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isBackendUser() {
        try {
            LoginUser loginUser = getLoginUser();
            if (Objects.isNull(loginUser) || Objects.isNull(loginUser.getUser())) {
                return false;
            }
            SysUser user = loginUser.getUser();
            if (user.isAdmin()) {
                return true;
            }
            if (Objects.nonNull(loginUser.getPermissions())
                    && !loginUser.getPermissions().isEmpty()) {
                return true;
            }
            return isBackendAccount(user);
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isBackendAccount(SysUser user) {
        if (Objects.isNull(user)) {
            return false;
        }
        if (user.isAdmin()) {
            return true;
        }
        List<SysRole> roles = user.getRoles();
        return Objects.nonNull(roles)
                && roles.stream()
                        .filter(Objects::nonNull)
                        .map(SysRole::getRoleId)
                        .filter(Objects::nonNull)
                        .anyMatch(roleId -> !Objects.equals(C_SIDE_DEFAULT_ROLE_ID, roleId));
    }

    public static boolean hasPermi(String permission) {
        return hasPermi(getLoginUser().getPermissions(), permission);
    }

    public static boolean hasPermi(Collection<String> authorities, String permission) {
        return authorities.stream()
                .filter(StringUtils::hasText)
                .anyMatch(x -> Constants.ALL_PERMISSION.equals(x) || PatternMatchUtils.simpleMatch(x, permission));
    }

    public static boolean hasRole(String role) {
        List<SysRole> roleList = getLoginUser().getUser().getRoles();
        Collection<String> roles = roleList.stream().map(SysRole::getRoleKey).collect(Collectors.toSet());
        return hasRole(roles, role);
    }

    public static boolean hasRole(Collection<String> roles, String role) {
        return roles.stream()
                .filter(StringUtils::hasText)
                .anyMatch(x -> Constants.SUPER_ADMIN.equals(x) || PatternMatchUtils.simpleMatch(x, role));
    }
}
