package cn.tolim.righthand.core.web.service;

import cn.tolim.righthand.communal.core.domain.entity.SysUser;
import cn.tolim.righthand.communal.core.domain.model.LoginUser;
import org.springframework.stereotype.Service;

@Service
public class LoginUserFactory {

    private final SysPermissionService permissionService;

    public LoginUserFactory(SysPermissionService permissionService) {
        this.permissionService = permissionService;
    }

    public LoginUser createLoginUser(SysUser user) {
        return new LoginUser(user.getUserId(), user, permissionService.getMenuPermission(user));
    }
}
