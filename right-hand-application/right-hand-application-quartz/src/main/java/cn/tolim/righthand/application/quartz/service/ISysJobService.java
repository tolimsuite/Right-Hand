package cn.tolim.righthand.application.quartz.service;

import cn.tolim.righthand.application.quartz.domain.SysJob;
import cn.tolim.righthand.application.quartz.domain.SysJobDbPressure;
import cn.tolim.righthand.application.quartz.domain.SysJobFrequencyAdvice;
import cn.tolim.righthand.communal.exception.job.TaskException;
import java.util.List;
import org.quartz.SchedulerException;

public interface ISysJobService {
    public List<SysJob> selectJobList(SysJob job);

    public SysJob selectJobById(Long jobId);

    public int pauseJob(SysJob job) throws SchedulerException;

    public int resumeJob(SysJob job) throws SchedulerException;

    public int deleteJob(SysJob job) throws SchedulerException;

    public void deleteJobByIds(Long[] jobIds) throws SchedulerException;

    public int changeStatus(SysJob job) throws SchedulerException;

    public boolean run(SysJob job) throws SchedulerException;

    public int insertJob(SysJob job) throws SchedulerException, TaskException;

    public int updateJob(SysJob job) throws SchedulerException, TaskException;

    public boolean checkCronExpressionIsValid(String cronExpression);

    public SysJobDbPressure getDbPressure();

    public List<SysJobFrequencyAdvice> listFrequencyAdvice();
}
