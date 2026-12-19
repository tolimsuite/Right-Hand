package cn.tolim.righthand.application.core.user.service;

import cn.tolim.righthand.application.core.user.dto.AdminUserCreateRequest;
import cn.tolim.righthand.application.core.user.vo.AdminUserCreateVO;

public interface IAdminUserCreateService {

    AdminUserCreateVO createUser(AdminUserCreateRequest request, String operator);
}
