package cn.tolim.righthand.application.quartz.util;

import cn.tolim.righthand.application.quartz.domain.SysJob;
import cn.tolim.righthand.application.quartz.domain.SysJobLog;
import cn.tolim.righthand.application.quartz.service.ISysJobLogService;
import cn.tolim.righthand.communal.constant.Constants;
import cn.tolim.righthand.communal.constant.ScheduleConstants;
import cn.tolim.righthand.communal.utils.ExceptionUtil;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.communal.utils.bean.BeanUtils;
import cn.tolim.righthand.communal.utils.spring.SpringUtils;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Date;
import org.quartz.Job;
import org.quartz.JobExecutionContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public abstract class AbstractQuartzJob implements Job {
    private static final Logger log = LoggerFactory.getLogger(AbstractQuartzJob.class);

    private static ThreadLocal<Date> threadLocal = new ThreadLocal<>();

    @Override
    public void execute(JobExecutionContext context) {
        SysJob sysJob = new SysJob();
        BeanUtils.copyBeanProp(sysJob, context.getMergedJobDataMap().get(ScheduleConstants.TASK_PROPERTIES));
        try {
            before(context, sysJob);
            if (sysJob != null) {
                doExecute(context, sysJob);
            }
            after(context, sysJob, null);
        } catch (Exception e) {
            log.error(Messages.get("log.application_quartz.util.abstract_quartz_job.1"), e);
            after(context, sysJob, e);
        }
    }

    protected void before(JobExecutionContext context, SysJob sysJob) {
        threadLocal.set(new Date());
    }

    protected void after(JobExecutionContext context, SysJob sysJob, Exception e) {
        Date startTime = threadLocal.get();
        threadLocal.remove();

        final SysJobLog sysJobLog = new SysJobLog();
        sysJobLog.setJobName(sysJob.getJobName());
        sysJobLog.setJobGroup(sysJob.getJobGroup());
        sysJobLog.setInvokeTarget(sysJob.getInvokeTarget());
        sysJobLog.setStartTime(startTime);
        sysJobLog.setStopTime(new Date());
        long runMs =
                sysJobLog.getStopTime().getTime() - sysJobLog.getStartTime().getTime();
        sysJobLog.setJobMessage(
                Messages.get("error.application_quartz.util.abstract_quartz_job.1", sysJobLog.getJobName(), runMs));
        if (e != null) {
            sysJobLog.setStatus(Constants.FAIL);
            String errorMsg = StringUtils.substring(ExceptionUtil.getExceptionMessage(e), 0, 2000);
            sysJobLog.setExceptionInfo(errorMsg);
        } else {
            sysJobLog.setStatus(Constants.SUCCESS);
        }

        if (!shouldPersist(e, runMs)) {
            return;
        }

        SpringUtils.getBean(ISysJobLogService.class).addJobLog(sysJobLog);
    }

    private boolean shouldPersist(Exception e, long runMs) {
        if (e != null) {
            return true;
        }
        String mode;
        long slowMs;
        try {
            org.springframework.core.env.Environment env =
                    SpringUtils.getBean(org.springframework.core.env.Environment.class);
            mode = env.getProperty("right-hand.jobLog.mode", "failAndSlow");
            slowMs = Long.parseLong(env.getProperty("right-hand.jobLog.slowMs", "5000"));
        } catch (Exception ex) {
            mode = "failAndSlow";
            slowMs = 5000L;
        }
        if ("all".equalsIgnoreCase(mode)) {
            return true;
        }
        if ("failOnly".equalsIgnoreCase(mode)) {
            return false;
        }
        return runMs >= slowMs;
    }

    protected abstract void doExecute(JobExecutionContext context, SysJob sysJob) throws Exception;
}
