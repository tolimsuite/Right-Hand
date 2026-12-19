package cn.tolim.righthand.core.service;

import cn.tolim.righthand.core.domain.SysLogininfor;
import java.util.List;

public interface ISysLogininforService {
    public void insertLogininfor(SysLogininfor logininfor);

    public List<SysLogininfor> selectLogininforList(SysLogininfor logininfor);

    public List<SysLogininfor> selectLogininforByUserId(Long userId);

    public int deleteLogininforByIds(Long[] infoIds);

    public void cleanLogininfor();
}
