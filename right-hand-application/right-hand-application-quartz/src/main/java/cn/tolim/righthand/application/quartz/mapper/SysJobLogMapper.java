package cn.tolim.righthand.application.quartz.mapper;

import cn.tolim.righthand.application.quartz.domain.SysJobLog;
import java.util.List;

public interface SysJobLogMapper {
    public List<SysJobLog> selectJobLogList(SysJobLog jobLog);

    public List<SysJobLog> selectJobLogAll();

    public SysJobLog selectJobLogById(Long jobLogId);

    public int insertJobLog(SysJobLog jobLog);

    public int deleteJobLogByIds(Long[] logIds);

    public int deleteJobLogById(Long jobId);

    public void cleanJobLog();
}
