package cn.tolim.righthand.application.core.system.mapper;

import cn.tolim.righthand.communal.core.domain.entity.SysUser;
import java.util.Date;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface SysUserMapper {
    public List<SysUser> selectUserList(SysUser sysUser);

    public List<SysUser> selectAllocatedList(SysUser user);

    public List<SysUser> selectUnallocatedList(SysUser user);

    public SysUser selectUserByUserName(String userName);

    public SysUser selectUserByUserNameIncludingDeleted(String userName);

    public Integer lockBrainIdUserProvision(String userName);

    public SysUser selectUserById(Long userId);

    public int insertUser(SysUser user);

    public int updateUser(SysUser user);

    public int updateUserAvatar(@Param("userId") Long userId, @Param("avatar") String avatar);

    public int updateUserStatus(@Param("userId") Long userId, @Param("status") String status);

    public int updateLoginInfo(
            @Param("userId") Long userId, @Param("loginIp") String loginIp, @Param("loginDate") Date loginDate);

    public int deleteUserById(Long userId);

    public int deleteUserByIds(Long[] userIds);

    public SysUser checkUserNameUnique(String userName);

    public SysUser checkPhoneUnique(String phonenumber);

    public SysUser checkEmailUnique(String email);
}
