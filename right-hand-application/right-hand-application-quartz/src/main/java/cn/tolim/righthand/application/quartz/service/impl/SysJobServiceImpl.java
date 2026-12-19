package cn.tolim.righthand.application.quartz.service.impl;

import cn.tolim.righthand.application.quartz.domain.SysJob;
import cn.tolim.righthand.application.quartz.domain.SysJobDbPressure;
import cn.tolim.righthand.application.quartz.domain.SysJobFrequencyAdvice;
import cn.tolim.righthand.application.quartz.mapper.SysJobMapper;
import cn.tolim.righthand.application.quartz.registry.FixedJobRegistry;
import cn.tolim.righthand.application.quartz.service.ISysJobService;
import cn.tolim.righthand.application.quartz.util.CronIntervalUtils;
import cn.tolim.righthand.application.quartz.util.CronUtils;
import cn.tolim.righthand.application.quartz.util.ScheduleUtils;
import cn.tolim.righthand.communal.constant.ScheduleConstants;
import cn.tolim.righthand.communal.exception.job.TaskException;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.communal.utils.spring.SpringUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import com.alibaba.druid.pool.DruidDataSource;
import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.quartz.JobDataMap;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class SysJobServiceImpl implements ISysJobService {
    private static final double PRESSURE_WEIGHT_USAGE = 0.7;

    private static final double PRESSURE_WEIGHT_WAIT = 0.3;

    private static final double PRESSURE_LOW_LIMIT = 0.4;

    private static final double PRESSURE_MEDIUM_LIMIT = 0.7;

    @Autowired
    private Scheduler scheduler;

    @Autowired
    private SysJobMapper jobMapper;

    @PostConstruct
    public void init() throws SchedulerException, TaskException {
        scheduler.clear();
        healRegistryJobs();
        List<SysJob> jobList = jobMapper.selectJobAll();
        for (SysJob job : jobList) {
            ScheduleUtils.createScheduleJob(scheduler, job);
        }
    }

    private void healRegistryJobs() {
        List<SysJob> jobList = jobMapper.selectJobAll();
        for (FixedJobRegistry.JobDef def : FixedJobRegistry.all()) {
            SysJob existing = null;
            for (SysJob job : jobList) {
                if (Objects.equals(FixedJobRegistry.normalize(job.getInvokeTarget()), def.getTarget())) {
                    existing = job;
                    break;
                }
            }
            if (Objects.isNull(existing)) {
                SysJob seed = def.toSeedJob();
                jobMapper.insertJob(seed);
                log.info("系统任务缺失，已按注册表补齐: {} ({})", def.getJobName(), def.getInvokeTarget());
                continue;
            }
            boolean changed = false;
            if (!Objects.equals(existing.getJobType(), def.getJobType())) {
                existing.setJobType(def.getJobType());
                changed = true;
            }
            if (def.isFixed()) {
                if (Objects.equals(ScheduleConstants.Status.PAUSE.getValue(), existing.getStatus())) {
                    existing.setStatus(ScheduleConstants.Status.NORMAL.getValue());
                    changed = true;
                    log.warn("固定任务处于暂停状态，已自动恢复: {}", existing.getJobName());
                }
                if (!CronIntervalUtils.isWithinRange(
                        existing.getCronExpression(), def.getMinIntervalSeconds(), def.getMaxIntervalSeconds())) {
                    log.warn(
                            "固定任务频率越界，已重置为基准频率: {} [{} -> {}]",
                            existing.getJobName(),
                            existing.getCronExpression(),
                            def.getDefaultCron());
                    existing.setCronExpression(def.getDefaultCron());
                    changed = true;
                }
            }
            if (changed) {
                existing.setUpdateBy("system");
                jobMapper.updateJob(existing);
            }
        }
    }

    @Override
    public List<SysJob> selectJobList(SysJob job) {
        return jobMapper.selectJobList(job);
    }

    @Override
    public SysJob selectJobById(Long jobId) {
        return jobMapper.selectJobById(jobId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int pauseJob(SysJob job) throws SchedulerException {
        assertNotFixed(job, "暂停");
        Long jobId = job.getJobId();
        String jobGroup = job.getJobGroup();
        job.setStatus(ScheduleConstants.Status.PAUSE.getValue());
        int rows = jobMapper.updateJob(job);
        if (rows > 0) {
            scheduler.pauseJob(ScheduleUtils.getJobKey(jobId, jobGroup));
        }
        return rows;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int resumeJob(SysJob job) throws SchedulerException {
        Long jobId = job.getJobId();
        String jobGroup = job.getJobGroup();
        job.setStatus(ScheduleConstants.Status.NORMAL.getValue());
        int rows = jobMapper.updateJob(job);
        if (rows > 0) {
            scheduler.resumeJob(ScheduleUtils.getJobKey(jobId, jobGroup));
        }
        return rows;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int deleteJob(SysJob job) throws SchedulerException {
        assertNotFixed(job, "删除");
        Long jobId = job.getJobId();
        String jobGroup = job.getJobGroup();
        int rows = jobMapper.deleteJobById(jobId);
        if (rows > 0) {
            scheduler.deleteJob(ScheduleUtils.getJobKey(jobId, jobGroup));
        }
        return rows;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteJobByIds(Long[] jobIds) throws SchedulerException {
        for (Long jobId : jobIds) {
            SysJob job = jobMapper.selectJobById(jobId);
            if (Objects.isNull(job)) {
                continue;
            }
            deleteJob(job);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int changeStatus(SysJob job) throws SchedulerException {
        int rows = 0;
        String status = job.getStatus();
        if (ScheduleConstants.Status.NORMAL.getValue().equals(status)) {
            rows = resumeJob(job);
        } else if (ScheduleConstants.Status.PAUSE.getValue().equals(status)) {
            rows = pauseJob(job);
        }
        return rows;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean run(SysJob job) throws SchedulerException {
        boolean result = false;
        Long jobId = job.getJobId();
        String jobGroup = job.getJobGroup();
        SysJob properties = selectJobById(job.getJobId());
        JobDataMap dataMap = new JobDataMap();
        dataMap.put(ScheduleConstants.TASK_PROPERTIES, properties);
        JobKey jobKey = ScheduleUtils.getJobKey(jobId, jobGroup);
        if (scheduler.checkExists(jobKey)) {
            result = true;
            scheduler.triggerJob(jobKey, dataMap);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int insertJob(SysJob job) throws SchedulerException, TaskException {
        FixedJobRegistry.JobDef def = FixedJobRegistry.find(job.getInvokeTarget());
        if (Objects.nonNull(def)) {
            log.error("新增定时任务被拒绝：调用目标 {} 属于系统注册表任务，由启动自愈统一管理", job.getInvokeTarget());
            throw new ServiceException("系统任务禁止手工创建");
        }
        job.setJobType(ScheduleConstants.JOB_TYPE_OPTIONAL);
        job.setStatus(ScheduleConstants.Status.PAUSE.getValue());
        int rows = jobMapper.insertJob(job);
        if (rows > 0) {
            ScheduleUtils.createScheduleJob(scheduler, job);
        }
        return rows;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int updateJob(SysJob job) throws SchedulerException, TaskException {
        SysJob properties = selectJobById(job.getJobId());
        if (Objects.isNull(properties)) {
            log.error("修改定时任务失败：任务不存在, jobId={}", job.getJobId());
            throw new ServiceException("任务不存在");
        }
        FixedJobRegistry.JobDef def = FixedJobRegistry.find(properties.getInvokeTarget());
        boolean fixed = isFixedJob(properties, def);
        if (fixed) {
            if (StringUtils.isNotEmpty(job.getInvokeTarget())
                    && !Objects.equals(
                            FixedJobRegistry.normalize(job.getInvokeTarget()),
                            FixedJobRegistry.normalize(properties.getInvokeTarget()))) {
                log.error(
                        "固定任务禁止修改调用目标: jobId={}, {} -> {}",
                        job.getJobId(),
                        properties.getInvokeTarget(),
                        job.getInvokeTarget());
                throw new ServiceException("固定任务禁止改目标");
            }
            if (Objects.equals(ScheduleConstants.Status.PAUSE.getValue(), job.getStatus())) {
                log.error("固定任务禁止暂停: jobId={}, jobName={}", job.getJobId(), properties.getJobName());
                throw new ServiceException("固定任务禁止暂停");
            }
            if (Objects.nonNull(def)
                    && StringUtils.isNotEmpty(job.getCronExpression())
                    && !CronIntervalUtils.isWithinRange(
                            job.getCronExpression(), def.getMinIntervalSeconds(), def.getMaxIntervalSeconds())) {
                log.error(
                        "固定任务频率越界: jobId={}, cron={}, 安全范围=[{}s, {}s]",
                        job.getJobId(),
                        job.getCronExpression(),
                        def.getMinIntervalSeconds(),
                        def.getMaxIntervalSeconds());
                throw new ServiceException("频率超出安全范围");
            }
        }
        job.setJobType(Objects.nonNull(def) ? def.getJobType() : properties.getJobType());
        int rows = jobMapper.updateJob(job);
        if (rows > 0) {
            SysJob updated = selectJobById(job.getJobId());
            updateSchedulerJob(updated, properties.getJobGroup());
        }
        return rows;
    }

    public void updateSchedulerJob(SysJob job, String jobGroup) throws SchedulerException, TaskException {
        Long jobId = job.getJobId();
        JobKey jobKey = ScheduleUtils.getJobKey(jobId, jobGroup);
        if (scheduler.checkExists(jobKey)) {
            scheduler.deleteJob(jobKey);
        }
        ScheduleUtils.createScheduleJob(scheduler, job);
    }

    @Override
    public boolean checkCronExpressionIsValid(String cronExpression) {
        return CronUtils.isValid(cronExpression);
    }

    @Override
    public SysJobDbPressure getDbPressure() {
        SysJobDbPressure pressure = new SysJobDbPressure();
        try {
            Object bean = SpringUtils.getBean("masterDataSource");
            if (!(bean instanceof DruidDataSource)) {
                pressure.setAvailable(false);
                pressure.setScore(0d);
                pressure.setLevel("LOW");
                return pressure;
            }
            DruidDataSource ds = (DruidDataSource) bean;
            int active = ds.getActiveCount();
            int maxActive = Math.max(1, ds.getMaxActive());
            int pooling = ds.getPoolingCount();
            int waitThread = ds.getWaitThreadCount();
            double usage = Math.min(1d, active / (double) maxActive);
            double waitRatio = Math.min(1d, waitThread / (double) maxActive);
            double score = Math.min(1d, PRESSURE_WEIGHT_USAGE * usage + PRESSURE_WEIGHT_WAIT * waitRatio);
            pressure.setAvailable(true);
            pressure.setActiveCount(active);
            pressure.setMaxActive(maxActive);
            pressure.setPoolingCount(pooling);
            pressure.setWaitThreadCount(waitThread);
            pressure.setPoolUsagePercent(Math.round(usage * 10000d) / 100d);
            pressure.setScore(Math.round(score * 100d) / 100d);
            pressure.setLevel(resolvePressureLevel(score));
        } catch (Exception e) {
            log.warn("采集数据库压力失败，按低压力兜底: {}", e.getMessage());
            pressure.setAvailable(false);
            pressure.setScore(0d);
            pressure.setLevel("LOW");
        }
        return pressure;
    }

    @Override
    public List<SysJobFrequencyAdvice> listFrequencyAdvice() {
        SysJobDbPressure pressure = getDbPressure();
        double score = Objects.isNull(pressure.getScore()) ? 0d : pressure.getScore();
        List<SysJob> jobList = jobMapper.selectJobAll();
        List<SysJobFrequencyAdvice> result = new ArrayList<>();
        for (FixedJobRegistry.JobDef def : FixedJobRegistry.all()) {
            SysJobFrequencyAdvice advice = new SysJobFrequencyAdvice();
            advice.setJobName(def.getJobName());
            advice.setTarget(def.getTarget());
            advice.setJobType(def.getJobType());
            advice.setBaseCron(def.getDefaultCron());
            advice.setMinIntervalSeconds(def.getMinIntervalSeconds());
            advice.setMaxIntervalSeconds(def.getMaxIntervalSeconds());
            advice.setDaily(def.isDaily());
            advice.setRemark(def.getRemark());
            for (SysJob job : jobList) {
                if (Objects.equals(FixedJobRegistry.normalize(job.getInvokeTarget()), def.getTarget())) {
                    advice.setJobId(job.getJobId());
                    advice.setCurrentCron(job.getCronExpression());
                    advice.setCurrentStatus(job.getStatus());
                    advice.setCurrentIntervalSeconds(
                            CronIntervalUtils.estimateIntervalSeconds(job.getCronExpression()));
                    break;
                }
            }
            if (def.isDaily()) {
                advice.setRecommendedCron(def.getDefaultCron());
                advice.setRecommendedIntervalSeconds((long) def.getBaseIntervalSeconds());
            } else {
                int recommended = (int) Math.round(def.getBaseIntervalSeconds() * (1d + score));
                if (def.getMinIntervalSeconds() > 0) {
                    recommended = Math.max(recommended, def.getMinIntervalSeconds());
                }
                if (def.getMaxIntervalSeconds() > 0) {
                    recommended = Math.min(recommended, def.getMaxIntervalSeconds());
                }
                String recommendedCron = CronIntervalUtils.buildCron(recommended);
                advice.setRecommendedCron(recommendedCron);
                advice.setRecommendedIntervalSeconds(CronIntervalUtils.estimateIntervalSeconds(recommendedCron));
            }
            result.add(advice);
        }
        return result;
    }

    private String resolvePressureLevel(double score) {
        if (score < PRESSURE_LOW_LIMIT) {
            return "LOW";
        }
        if (score < PRESSURE_MEDIUM_LIMIT) {
            return "MEDIUM";
        }
        return "HIGH";
    }

    private boolean isFixedJob(SysJob job, FixedJobRegistry.JobDef def) {
        if (Objects.nonNull(def)) {
            return def.isFixed();
        }
        return Objects.equals(ScheduleConstants.JOB_TYPE_FIXED, job.getJobType());
    }

    private void assertNotFixed(SysJob job, String action) {
        SysJob record = job;
        if (StringUtils.isEmpty(record.getInvokeTarget()) && Objects.nonNull(record.getJobId())) {
            SysJob db = jobMapper.selectJobById(record.getJobId());
            if (Objects.nonNull(db)) {
                record = db;
            }
        }
        FixedJobRegistry.JobDef def = FixedJobRegistry.find(record.getInvokeTarget());
        if (isFixedJob(record, def)) {
            log.error("固定任务禁止{}: jobId={}, jobName={}", action, record.getJobId(), record.getJobName());
            throw new ServiceException("固定任务禁止" + action);
        }
    }
}
