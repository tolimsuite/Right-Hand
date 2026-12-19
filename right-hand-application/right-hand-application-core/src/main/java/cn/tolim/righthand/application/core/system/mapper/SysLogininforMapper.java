package cn.tolim.righthand.application.core.system.mapper;

import cn.tolim.righthand.core.domain.SysLogininfor;
import java.util.Date;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface SysLogininforMapper {
    public void insertLogininfor(SysLogininfor logininfor);

    public List<SysLogininfor> selectLogininforBeforeTime(@Param("cutoff") Date cutoff, @Param("limit") int limit);

    public List<SysLogininfor> selectLogininforList(SysLogininfor logininfor);

    public List<SysLogininfor> selectLogininforByUserId(@Param("userId") Long userId);

    public int deleteLogininforByIds(Long[] infoIds);

    public int cleanLogininfor();
}
