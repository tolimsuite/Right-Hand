package cn.tolim.righthand.application.quartz.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.quartz.domain.SysJob;
import cn.tolim.righthand.application.quartz.service.ISysJobService;
import cn.tolim.righthand.application.quartz.util.CronUtils;
import cn.tolim.righthand.application.quartz.util.ScheduleUtils;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.constant.Constants;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.exception.job.TaskException;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.communal.utils.poi.ExcelUtil;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.page.TableDataInfo;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.quartz.SchedulerException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(API_PATH + "/monitor/job")
public class SysJobController extends BaseController {
    @Autowired
    private ISysJobService jobService;

    @PreAuthorize("@ss.hasPermi('monitor:job:list')")
    @GetMapping("/list")
    public TableDataInfo list(SysJob sysJob) {
        startPage();
        List<SysJob> list = jobService.selectJobList(sysJob);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('monitor:job:list')")
    @GetMapping("/dbPressure")
    public AjaxResult dbPressure() {
        return success(jobService.getDbPressure());
    }

    @PreAuthorize("@ss.hasPermi('monitor:job:list')")
    @GetMapping("/frequencyAdvice")
    public AjaxResult frequencyAdvice() {
        return success(jobService.listFrequencyAdvice());
    }

    @PreAuthorize("@ss.hasPermi('monitor:job:export')")
    @Log(title = "定时任务", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, SysJob sysJob) {
        List<SysJob> list = jobService.selectJobList(sysJob);
        ExcelUtil<SysJob> util = new ExcelUtil<SysJob>(SysJob.class);
        util.exportExcel(response, list, "定时任务");
    }

    @PreAuthorize("@ss.hasPermi('monitor:job:query')")
    @GetMapping(value = "/{jobId}")
    public AjaxResult getInfo(@PathVariable("jobId") Long jobId) {
        return success(jobService.selectJobById(jobId));
    }

    @PreAuthorize("@ss.hasPermi('monitor:job:add')")
    @Log(title = "定时任务", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody SysJob job) throws SchedulerException, TaskException {
        if (!CronUtils.isValid(job.getCronExpression())) {
            return error(Messages.get("message.application_quartz.controller.sys_job_controller.1", job.getJobName()));
        } else if (StringUtils.containsIgnoreCase(job.getInvokeTarget(), Constants.LOOKUP_RMI)) {
            return error(Messages.get("message.application_quartz.controller.sys_job_controller.2", job.getJobName()));
        } else if (StringUtils.containsAnyIgnoreCase(
                job.getInvokeTarget(), new String[] {Constants.LOOKUP_LDAP, Constants.LOOKUP_LDAPS})) {
            return error(Messages.get("message.application_quartz.controller.sys_job_controller.3", job.getJobName()));
        } else if (StringUtils.containsAnyIgnoreCase(
                job.getInvokeTarget(), new String[] {Constants.HTTP, Constants.HTTPS})) {
            return error(Messages.get("message.application_quartz.controller.sys_job_controller.4", job.getJobName()));
        } else if (StringUtils.containsAnyIgnoreCase(job.getInvokeTarget(), Constants.JOB_ERROR_STR)) {
            return error(Messages.get("message.application_quartz.controller.sys_job_controller.5", job.getJobName()));
        } else if (!ScheduleUtils.whiteList(job.getInvokeTarget())) {
            return error(Messages.get("message.application_quartz.controller.sys_job_controller.6", job.getJobName()));
        }
        job.setCreateBy(getUsername());
        return toAjax(jobService.insertJob(job));
    }

    @PreAuthorize("@ss.hasPermi('monitor:job:edit')")
    @Log(title = "定时任务", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody SysJob job) throws SchedulerException, TaskException {
        if (!CronUtils.isValid(job.getCronExpression())) {
            return error(Messages.get("message.application_quartz.controller.sys_job_controller.7", job.getJobName()));
        } else if (StringUtils.containsIgnoreCase(job.getInvokeTarget(), Constants.LOOKUP_RMI)) {
            return error(Messages.get("message.application_quartz.controller.sys_job_controller.8", job.getJobName()));
        } else if (StringUtils.containsAnyIgnoreCase(
                job.getInvokeTarget(), new String[] {Constants.LOOKUP_LDAP, Constants.LOOKUP_LDAPS})) {
            return error(Messages.get("message.application_quartz.controller.sys_job_controller.9", job.getJobName()));
        } else if (StringUtils.containsAnyIgnoreCase(
                job.getInvokeTarget(), new String[] {Constants.HTTP, Constants.HTTPS})) {
            return error(Messages.get("message.application_quartz.controller.sys_job_controller.10", job.getJobName()));
        } else if (StringUtils.containsAnyIgnoreCase(job.getInvokeTarget(), Constants.JOB_ERROR_STR)) {
            return error(Messages.get("message.application_quartz.controller.sys_job_controller.11", job.getJobName()));
        } else if (!ScheduleUtils.whiteList(job.getInvokeTarget())) {
            return error(Messages.get("message.application_quartz.controller.sys_job_controller.12", job.getJobName()));
        }
        job.setUpdateBy(getUsername());
        return toAjax(jobService.updateJob(job));
    }

    @PreAuthorize("@ss.hasPermi('monitor:job:changeStatus')")
    @Log(title = "定时任务", businessType = BusinessType.UPDATE)
    @PutMapping("/changeStatus")
    public AjaxResult changeStatus(@RequestBody SysJob job) throws SchedulerException {
        SysJob newJob = jobService.selectJobById(job.getJobId());
        newJob.setStatus(job.getStatus());
        return toAjax(jobService.changeStatus(newJob));
    }

    @PreAuthorize("@ss.hasPermi('monitor:job:changeStatus')")
    @Log(title = "定时任务", businessType = BusinessType.UPDATE)
    @PutMapping("/run")
    public AjaxResult run(@RequestBody SysJob job) throws SchedulerException {
        boolean result = jobService.run(job);
        return result ? success() : error(Messages.get("message.application_quartz.controller.sys_job_controller.13"));
    }

    @PreAuthorize("@ss.hasPermi('monitor:job:remove')")
    @Log(title = "定时任务", businessType = BusinessType.DELETE)
    @DeleteMapping("/{jobIds}")
    public AjaxResult remove(@PathVariable Long[] jobIds) throws SchedulerException {
        jobService.deleteJobByIds(jobIds);
        return success();
    }
}
