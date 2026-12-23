package cn.tolim.righthand.application.core.system.mapper;

import cn.tolim.righthand.communal.core.domain.entity.SysRole;
import java.util.List;

public interface SysRoleMapper {
    public List<SysRole> selectRoleList(SysRole role);

    public List<SysRole> selectRolePermissionByUserId(Long userId);

    public List<SysRole> selectRoleAll();

    public List<Long> selectRoleListByUserId(Long userId);

    public SysRole selectRoleById(Long roleId);

    public List<SysRole> selectRolesByUserName(String userName);

    public SysRole selectRoleByRoleKey(String roleKey);

    public SysRole checkRoleNameUnique(String roleName);

    public SysRole checkRoleKeyUnique(String roleKey);

    public int updateRole(SysRole role);

    public int insertRole(SysRole role);

    public int deleteRoleById(Long roleId);

    public int deleteRoleByIds(Long[] roleIds);
}
