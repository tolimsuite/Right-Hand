package cn.tolim.righthand.application.core.user.dto;

import cn.tolim.righthand.communal.constant.UserConstants;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AdminUserCreateRequest {

    @Email(message = "邮箱格式错误")
    @Size(max = UserConstants.LOGIN_ACCOUNT_MAX_LENGTH, message = "邮箱长度超限")
    private String email;

    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式错误")
    private String phonenumber;
}
