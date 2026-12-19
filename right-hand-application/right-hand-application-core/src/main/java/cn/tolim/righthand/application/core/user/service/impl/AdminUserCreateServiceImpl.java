package cn.tolim.righthand.application.core.user.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.auth.util.UserAccountUtils;
import cn.tolim.righthand.application.core.user.dto.AdminUserCreateRequest;
import cn.tolim.righthand.application.core.user.service.IAdminUserCreateService;
import cn.tolim.righthand.application.core.user.vo.AdminUserCreateVO;
import cn.tolim.righthand.communal.constant.UserConstants;
import cn.tolim.righthand.communal.core.domain.entity.SysUser;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.core.service.ISysUserService;
import cn.tolim.righthand.support.exception.ServiceException;
import jakarta.annotation.Resource;
import java.util.Date;
import java.util.Locale;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class AdminUserCreateServiceImpl implements IAdminUserCreateService {

    private static final String ACCOUNT_TYPE_PHONE = "phone";

    private static final String PHONE_REGEX = "^1[3-9]\\d{9}$";

    private static final String EMAIL_REGEX = "^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}$";

    private static final String ACCOUNT_TYPE_EMAIL = "email";

    private static final String DEFAULT_STATUS = "0";

    private static final String DEFAULT_SEX = "2";

    private static final String DEFAULT_OPERATOR = "system";

    private static final int USERNAME_GENERATE_ATTEMPTS = 5;

    @Resource
    private ISysUserService userService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminUserCreateVO createUser(AdminUserCreateRequest request, String operator) {
        if (Objects.isNull(request)) {
            log.info("后台新增用户失败：请求为空");
            throw new ServiceException("参数不能为空");
        }

        String email = normalizeEmail(request.getEmail());
        String phonenumber = StrUtil.trim(request.getPhonenumber());
        boolean hasEmail = StrUtil.isNotBlank(email);
        boolean hasPhone = StrUtil.isNotBlank(phonenumber);
        if (Objects.equals(hasEmail, hasPhone)) {
            log.info("后台新增用户失败：邮箱和手机号未二选一");
            throw new ServiceException("联系方式二选一");
        }
        validateContact(email, phonenumber, hasEmail);

        SysUser user = new SysUser();
        user.setUserName(generateUniqueUserName());
        user.setNickName(UserAccountUtils.generateNickname());
        user.setEmail(hasEmail ? email : null);
        user.setPhonenumber(hasPhone ? phonenumber : null);
        user.setSex(DEFAULT_SEX);
        user.setStatus(DEFAULT_STATUS);
        user.setDelFlag(DEFAULT_STATUS);
        user.setRoleIds(new Long[] {UserAccountUtils.DEFAULT_ROLE_ID});
        user.setCreateBy(StrUtil.isBlank(operator) ? DEFAULT_OPERATOR : operator);
        user.setCreateTime(new Date());
        user.setPwdUpdateDate(new Date());

        user.setPassword(SecurityUtils.encryptPassword(UserAccountUtils.generateUnusablePassword()));

        try {
            int rows = userService.insertUser(user);
            if (rows <= 0 || Objects.isNull(user.getUserId())) {
                log.error("后台新增用户失败：用户未写入");
                throw new ServiceException("添加用户失败");
            }
        } catch (DuplicateKeyException e) {
            log.error("后台新增用户失败：联系方式重复, accountType={}", hasEmail ? ACCOUNT_TYPE_EMAIL : ACCOUNT_TYPE_PHONE, e);
            throw new ServiceException("账号已存在");
        }

        String account = hasEmail ? email : phonenumber;
        String accountType = hasEmail ? ACCOUNT_TYPE_EMAIL : ACCOUNT_TYPE_PHONE;
        log.info("后台新增用户成功: userId={}, accountType={}, operator={}", user.getUserId(), accountType, user.getCreateBy());
        return AdminUserCreateVO.builder()
                .userId(user.getUserId())
                .account(account)
                .accountType(accountType)
                .build();
    }

    private void validateContact(String email, String phonenumber, boolean hasEmail) {
        SysUser candidate = new SysUser();
        if (hasEmail) {
            if (email.length() > UserConstants.LOGIN_ACCOUNT_MAX_LENGTH || !email.matches(EMAIL_REGEX)) {
                log.info("后台新增用户失败：邮箱格式错误");
                throw new ServiceException("邮箱格式错误");
            }
            candidate.setEmail(email);
            if (!userService.checkEmailUnique(candidate)) {
                log.info("后台新增用户失败：邮箱已存在");
                throw new ServiceException("邮箱已存在");
            }
            return;
        }

        if (!phonenumber.matches(PHONE_REGEX)) {
            log.info("后台新增用户失败：手机号格式错误");
            throw new ServiceException("手机号格式错误");
        }
        candidate.setPhonenumber(phonenumber);
        if (!userService.checkPhoneUnique(candidate)) {
            log.info("后台新增用户失败：手机号已存在");
            throw new ServiceException("手机号已存在");
        }
    }

    private String generateUniqueUserName() {
        for (int attempt = 0; attempt < USERNAME_GENERATE_ATTEMPTS; attempt++) {
            String userName = UserAccountUtils.generateUserName();
            SysUser candidate = new SysUser();
            candidate.setUserName(userName);
            if (userService.checkUserNameUnique(candidate)) {
                return userName;
            }
        }
        log.error("后台新增用户失败：内部账号生成冲突");
        throw new ServiceException("账号生成失败");
    }

    private String normalizeEmail(String email) {
        return StrUtil.isBlank(email) ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
