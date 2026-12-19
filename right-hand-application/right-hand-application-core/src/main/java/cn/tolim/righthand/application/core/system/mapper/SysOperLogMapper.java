package cn.tolim.righthand.application.core.system.mapper;

import cn.tolim.righthand.core.domain.SysOperLog;
import java.util.Date;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface SysOperLogMapper {
    public void insertOperlog(SysOperLog operLog);

    public List<SysOperLog> selectOperLogBeforeTime(@Param("cutoff") Date cutoff, @Param("limit") int limit);

    public List<SysOperLog> selectOperLogList(SysOperLog operLog);

    public int deleteOperLogByIds(Long[] operIds);

    public SysOperLog selectOperLogById(Long operId);

    public void cleanOperLog();
}
