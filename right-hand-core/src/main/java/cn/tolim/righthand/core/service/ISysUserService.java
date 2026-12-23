package cn.tolim.righthand.core.service;

import cn.tolim.righthand.communal.core.domain.entity.SysUser;
import java.util.Date;
import java.util.List;

public interface ISysUserService {
    public List<SysUser> selectUserList(SysUser user);

    public List<SysUser> selectAllocatedList(SysUser user);

    public List<SysUser> selectUnallocatedList(SysUser user);

    public SysUser selectUserByUserName(String userName);

    public SysUser selectUserByUserNameIncludingDeleted(String userName);

    public SysUser provisionBrainIdUser(SysUser candidate);

    public SysUser selectUserById(Long userId);

    public String selectUserRoleGroup(String userName);

    public boolean checkUserNameUnique(SysUser user);

    public boolean checkPhoneUnique(SysUser user);

    public boolean checkEmailUnique(SysUser user);

    public void checkUserAllowed(SysUser user);

    public void checkUserAccess(Long userId);

    public int insertUser(SysUser user);

    public int updateUser(SysUser user);

    public void insertUserAuth(Long userId, Long[] roleIds);

    public int updateUserStatus(SysUser user);

    public boolean updateUserAvatar(Long userId, String avatar);

    public void updateLoginInfo(Long userId, String loginIp, Date loginDate);

    public int deleteUserById(Long userId);

    public int deleteUserByIds(Long[] userIds);

    public String importUser(List<SysUser> userList, Boolean isUpdateSupport, String operName);
}
