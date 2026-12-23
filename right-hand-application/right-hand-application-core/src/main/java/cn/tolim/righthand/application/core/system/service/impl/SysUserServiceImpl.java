package cn.tolim.righthand.application.core.system.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandUserProfile;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserProfileService;
import cn.tolim.righthand.application.core.system.mapper.SysRoleMapper;
import cn.tolim.righthand.application.core.system.mapper.SysUserMapper;
import cn.tolim.righthand.application.core.system.mapper.SysUserRoleMapper;
import cn.tolim.righthand.communal.constant.UserConstants;
import cn.tolim.righthand.communal.core.domain.entity.SysRole;
import cn.tolim.righthand.communal.core.domain.entity.SysUser;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.communal.utils.bean.BeanValidators;
import cn.tolim.righthand.communal.utils.spring.SpringUtils;
import cn.tolim.righthand.core.domain.SysUserRole;
import cn.tolim.righthand.core.service.ISysConfigService;
import cn.tolim.righthand.core.service.ISysUserService;
import cn.tolim.righthand.support.enums.UserStatus;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

@Service
public class SysUserServiceImpl implements ISysUserService {
    private static final Logger log = LoggerFactory.getLogger(SysUserServiceImpl.class);

    private static final String DEFAULT_ROLE_KEY = "common";

    private static final String DEFAULT_SEX = "2";

    private static final String BRAIN_ID_CREATE_BY = "brainid";

    @Autowired
    private SysUserMapper userMapper;

    @Autowired
    private SysRoleMapper roleMapper;

    @Autowired
    private SysUserRoleMapper userRoleMapper;

    @Autowired
    private ISysConfigService configService;

    @Autowired
    protected Validator validator;

    @Autowired
    private IRightHandUserProfileService userProfileService;

    @Override
    public List<SysUser> selectUserList(SysUser user) {
        return userMapper.selectUserList(user);
    }

    @Override
    public List<SysUser> selectAllocatedList(SysUser user) {
        return userMapper.selectAllocatedList(user);
    }

    @Override
    public List<SysUser> selectUnallocatedList(SysUser user) {
        return userMapper.selectUnallocatedList(user);
    }

    @Override
    public SysUser selectUserByUserName(String userName) {
        return userMapper.selectUserByUserName(userName);
    }

    @Override
    public SysUser selectUserByUserNameIncludingDeleted(String userName) {
        return userMapper.selectUserByUserNameIncludingDeleted(userName);
    }

    @Override
    public SysUser selectUserById(Long userId) {
        return userMapper.selectUserById(userId);
    }

    @Override
    public String selectUserRoleGroup(String userName) {
        List<SysRole> list = roleMapper.selectRolesByUserName(userName);
        if (CollectionUtils.isEmpty(list)) {
            return StringUtils.EMPTY;
        }
        return list.stream().map(SysRole::getRoleName).collect(Collectors.joining(","));
    }

    @Override
    public boolean checkUserNameUnique(SysUser user) {
        Long userId = StringUtils.isNull(user.getUserId()) ? -1L : user.getUserId();
        SysUser info = userMapper.checkUserNameUnique(user.getUserName());
        if (StringUtils.isNotNull(info) && info.getUserId().longValue() != userId.longValue()) {
            return UserConstants.NOT_UNIQUE;
        }
        return UserConstants.UNIQUE;
    }

    @Override
    public boolean checkPhoneUnique(SysUser user) {
        Long userId = StringUtils.isNull(user.getUserId()) ? -1L : user.getUserId();
        SysUser info = userMapper.checkPhoneUnique(user.getPhonenumber());
        if (StringUtils.isNotNull(info) && info.getUserId().longValue() != userId.longValue()) {
            return UserConstants.NOT_UNIQUE;
        }
        return UserConstants.UNIQUE;
    }

    @Override
    public boolean checkEmailUnique(SysUser user) {
        Long userId = StringUtils.isNull(user.getUserId()) ? -1L : user.getUserId();
        SysUser info = userMapper.checkEmailUnique(user.getEmail());
        if (StringUtils.isNotNull(info) && info.getUserId().longValue() != userId.longValue()) {
            return UserConstants.NOT_UNIQUE;
        }
        return UserConstants.UNIQUE;
    }

    @Override
    public void checkUserAllowed(SysUser user) {
        if (StringUtils.isNotNull(user.getUserId()) && user.isAdmin()) {
            throw new ServiceException(
                    Messages.get("error.application_core.system.service.impl.sys_user_service_impl.1"));
        }
    }

    @Override
    public void checkUserAccess(Long userId) {
        if (!SecurityUtils.isAdmin()) {
            SysUser user = new SysUser();
            user.setUserId(userId);
            List<SysUser> users = SpringUtils.getAopProxy(this).selectUserList(user);
            if (StringUtils.isEmpty(users)) {
                throw new ServiceException(
                        Messages.get("error.application_core.system.service.impl.sys_user_service_impl.2"));
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SysUser provisionBrainIdUser(SysUser candidate) {
        String userName = candidate.getUserName();
        userMapper.lockBrainIdUserProvision(userName);
        SysUser existing = userMapper.selectUserByUserNameIncludingDeleted(userName);
        if (existing != null) {
            return existing;
        }
        SysRole defaultRole = roleMapper.selectRoleByRoleKey(DEFAULT_ROLE_KEY);
        if (defaultRole == null || defaultRole.getRoleId() == null || SysRole.isAdmin(defaultRole.getRoleId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.system.service.impl.sys_user_service_impl.5"));
        }
        SysUser user = new SysUser();
        user.setUserName(userName);
        user.setNickName(StrUtil.isBlank(candidate.getNickName()) ? userName : candidate.getNickName());
        user.setEmail(candidate.getEmail());
        user.setPhonenumber(candidate.getPhonenumber());
        user.setAvatar(candidate.getAvatar());
        user.setSex(StrUtil.isBlank(candidate.getSex()) ? DEFAULT_SEX : candidate.getSex());
        user.setStatus(UserStatus.OK.getCode());
        user.setDelFlag(UserStatus.OK.getCode());
        user.setCreateBy(BRAIN_ID_CREATE_BY);
        user.setCreateTime(new Date());
        user.setRoleIds(new Long[] {defaultRole.getRoleId()});
        int rows = insertUser(user);
        if (rows <= 0 || user.getUserId() == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.system.service.impl.sys_user_service_impl.6"));
        }
        SysUser created = userMapper.selectUserByUserName(userName);
        if (created == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.system.service.impl.sys_user_service_impl.6"));
        }
        log.info(Messages.get("log.application_core.system.service.impl.sys_user_service_impl.3", user.getUserId()));
        return created;
    }

    @Override
    @Transactional
    public int insertUser(SysUser user) {
        normalizeContactFields(user);
        int rows = userMapper.insertUser(user);
        if (rows <= 0) {
            return rows;
        }
        insertUserRole(user);
        initUserProfile(user.getUserId(), user.getCreateBy());
        return rows;
    }

    private void initUserProfile(Long userId, String creator) {
        RightHandUserProfile userProfile = new RightHandUserProfile();
        userProfile.setUserId(userId);
        userProfile.setBalance(new java.math.BigDecimal("0.00"));
        userProfile.setFrozenBalance(new java.math.BigDecimal("0.00"));
        userProfile.setMemberLevel("normal");
        userProfile.setTotalConsumption(new java.math.BigDecimal("0.00"));
        userProfile.setBalanceReminderAvailable(0);
        userProfile.setPublishEnabled(1);
        userProfile.setDelFlag("0");
        userProfile.setCreateBy(StrUtil.isBlank(creator) ? "system" : creator);
        userProfile.setCreateTime(new Date());
        int rows = userProfileService.insertRightHandUserProfile(userProfile);
        if (rows <= 0) {
            log.error(Messages.get("log.application_core.system.service.impl.sys_user_service_impl.1", userId));
            throw new ServiceException(
                    Messages.get("error.application_core.system.service.impl.sys_user_service_impl.3"));
        }
        log.info(Messages.get("log.application_core.system.service.impl.sys_user_service_impl.2", userId));
    }

    @Override
    @Transactional
    public int updateUser(SysUser user) {
        normalizeContactFields(user);
        Long userId = user.getUserId();
        userRoleMapper.deleteUserRoleByUserId(userId);
        insertUserRole(user);
        return userMapper.updateUser(user);
    }

    @Override
    @Transactional
    public void insertUserAuth(Long userId, Long[] roleIds) {
        userRoleMapper.deleteUserRoleByUserId(userId);
        insertUserRole(userId, roleIds);
    }

    @Override
    public int updateUserStatus(SysUser user) {
        return userMapper.updateUserStatus(user.getUserId(), user.getStatus());
    }

    private void normalizeContactFields(SysUser user) {
        if (user == null) {
            return;
        }
        if (StrUtil.isBlank(user.getPhonenumber())) {
            user.setPhonenumber(null);
        }
        if (StrUtil.isBlank(user.getEmail())) {
            user.setEmail(null);
        }
    }

    @Override
    public boolean updateUserAvatar(Long userId, String avatar) {
        return userMapper.updateUserAvatar(userId, avatar) > 0;
    }

    public void updateLoginInfo(Long userId, String loginIp, Date loginDate) {
        userMapper.updateLoginInfo(userId, loginIp, loginDate);
    }

    public void insertUserRole(SysUser user) {
        this.insertUserRole(user.getUserId(), user.getRoleIds());
    }

    public void insertUserRole(Long userId, Long[] roleIds) {
        if (StringUtils.isNotEmpty(roleIds)) {
            List<SysUserRole> list = new ArrayList<SysUserRole>(roleIds.length);
            for (Long roleId : roleIds) {
                SysUserRole ur = new SysUserRole();
                ur.setUserId(userId);
                ur.setRoleId(roleId);
                list.add(ur);
            }
            userRoleMapper.batchUserRole(list);
        }
    }

    @Override
    @Transactional
    public int deleteUserById(Long userId) {
        userRoleMapper.deleteUserRoleByUserId(userId);
        return userMapper.deleteUserById(userId);
    }

    @Override
    @Transactional
    public int deleteUserByIds(Long[] userIds) {
        for (Long userId : userIds) {
            checkUserAllowed(new SysUser(userId));
            checkUserAccess(userId);
        }
        userRoleMapper.deleteUserRole(userIds);
        return userMapper.deleteUserByIds(userIds);
    }

    @Override
    public String importUser(List<SysUser> userList, Boolean isUpdateSupport, String operName) {
        if (StringUtils.isNull(userList) || userList.size() == 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.system.service.impl.sys_user_service_impl.4"));
        }
        int successNum = 0;
        int failureNum = 0;
        StringBuilder successMsg = new StringBuilder();
        StringBuilder failureMsg = new StringBuilder();
        for (SysUser user : userList) {
            try {
                SysUser u = userMapper.selectUserByUserName(user.getUserName());
                if (StringUtils.isNull(u)) {
                    BeanValidators.validateWithException(validator, user);
                    String password = configService.selectConfigByKey("sys.user.initPassword");
                    user.setPassword(SecurityUtils.encryptPassword(password));
                    user.setCreateBy(operName);
                    normalizeContactFields(user);
                    userMapper.insertUser(user);
                    successNum++;
                    successMsg.append("<br/>" + successNum + "、账号 " + user.getUserName() + " 导入成功");
                } else if (isUpdateSupport) {
                    BeanValidators.validateWithException(validator, user);
                    checkUserAllowed(u);
                    checkUserAccess(u.getUserId());
                    user.setUserId(u.getUserId());
                    user.setUpdateBy(operName);
                    normalizeContactFields(user);
                    userMapper.updateUser(user);
                    successNum++;
                    successMsg.append("<br/>" + successNum + "、账号 " + user.getUserName() + " 更新成功");
                } else {
                    failureNum++;
                    failureMsg.append("<br/>" + failureNum + "、账号 " + user.getUserName() + " 已存在");
                }
            } catch (Exception e) {
                failureNum++;
                String msg = "<br/>" + failureNum + "、账号 " + user.getUserName() + " 导入失败：";
                failureMsg.append(msg + e.getMessage());
                log.error(msg, e);
            }
        }
        if (failureNum > 0) {
            failureMsg.insert(0, "很抱歉，导入失败！共 " + failureNum + " 条数据格式不正确，错误如下：");
            throw new ServiceException(failureMsg.toString());
        } else {
            successMsg.insert(0, "恭喜您，数据已全部导入成功！共 " + successNum + " 条，数据如下：");
        }
        return successMsg.toString();
    }
}
