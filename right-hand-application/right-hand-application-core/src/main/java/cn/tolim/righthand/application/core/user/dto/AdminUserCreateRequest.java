package cn.tolim.righthand.application.core.user.dto;

import cn.tolim.righthand.communal.constant.UserConstants;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AdminUserCreateRequest {

    @Email(message = "{validation.application_core.user.dto.admin_user_create_request.1}")
    @Size(
            max = UserConstants.LOGIN_ACCOUNT_MAX_LENGTH,
            message = "{validation.application_core.user.dto.admin_user_create_request.2}")
    private String email;

    @Pattern(
            regexp = "^$|^1[3-9]\\d{9}$",
            message = "{validation.application_core.user.dto.admin_user_create_request.3}")
    private String phonenumber;
}
