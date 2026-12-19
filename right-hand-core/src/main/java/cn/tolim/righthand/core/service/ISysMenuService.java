package cn.tolim.righthand.core.service;

import cn.tolim.righthand.communal.core.domain.TreeSelect;
import cn.tolim.righthand.communal.core.domain.entity.SysMenu;
import cn.tolim.righthand.core.domain.vo.RouterVo;
import java.util.List;
import java.util.Set;

public interface ISysMenuService {
    public List<SysMenu> selectMenuList(Long userId);

    public List<SysMenu> selectMenuList(SysMenu menu, Long userId);

    public Set<String> selectMenuPermsByUserId(Long userId);

    public Set<String> selectMenuPermsByRoleId(Long roleId);

    public List<SysMenu> selectMenuTreeByUserId(Long userId);

    public List<Long> selectMenuListByRoleId(Long roleId);

    public List<RouterVo> buildMenus(List<SysMenu> menus);

    public List<SysMenu> buildMenuTree(List<SysMenu> menus);

    public List<TreeSelect> buildMenuTreeSelect(List<SysMenu> menus);

    public SysMenu selectMenuById(Long menuId);

    public boolean hasChildByMenuId(Long menuId);

    public boolean checkMenuExistRole(Long menuId);

    public int insertMenu(SysMenu menu);

    public int updateMenu(SysMenu menu);

    public int deleteMenuById(Long menuId);

    public boolean checkMenuNameUnique(SysMenu menu);

    public boolean checkRouteConfigUnique(SysMenu menu);
}
