package cn.tolim.righthand.application.quartz.service;

import cn.tolim.righthand.application.quartz.domain.SysJobLog;
import java.util.List;

public interface ISysJobLogService {
    public List<SysJobLog> selectJobLogList(SysJobLog jobLog);

    public SysJobLog selectJobLogById(Long jobLogId);

    public void addJobLog(SysJobLog jobLog);

    public int deleteJobLogByIds(Long[] logIds);

    public int deleteJobLogById(Long jobId);

    public void cleanJobLog();
}
