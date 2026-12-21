package cn.tolim.righthand.application.quartz.registry;

import cn.tolim.righthand.application.quartz.domain.SysJob;
import cn.tolim.righthand.communal.constant.ScheduleConstants;
import cn.tolim.righthand.communal.utils.StringUtils;
import java.util.List;
import java.util.Objects;

public final class FixedJobRegistry {
    private static final int SECONDS_PER_MINUTE = 60;

    public static final int DAILY_INTERVAL_SECONDS = 86400;

    private FixedJobRegistry() {}

    public static final class JobDef {
        private final String target;

        private final String invokeTarget;

        private final String jobName;

        private final String jobType;

        private final String defaultCron;

        private final String defaultStatus;

        private final int baseIntervalSeconds;

        private final int minIntervalSeconds;

        private final int maxIntervalSeconds;

        private final String misfirePolicy;

        private final String remark;

        private JobDef(
                String target,
                String invokeTarget,
                String jobName,
                String jobType,
                String defaultCron,
                String defaultStatus,
                int baseIntervalSeconds,
                int minIntervalSeconds,
                int maxIntervalSeconds,
                String misfirePolicy,
                String remark) {
            this.target = target;
            this.invokeTarget = invokeTarget;
            this.jobName = jobName;
            this.jobType = jobType;
            this.defaultCron = defaultCron;
            this.defaultStatus = defaultStatus;
            this.baseIntervalSeconds = baseIntervalSeconds;
            this.minIntervalSeconds = minIntervalSeconds;
            this.maxIntervalSeconds = maxIntervalSeconds;
            this.misfirePolicy = misfirePolicy;
            this.remark = remark;
        }

        public String getTarget() {
            return target;
        }

        public String getInvokeTarget() {
            return invokeTarget;
        }

        public String getJobName() {
            return jobName;
        }

        public String getJobType() {
            return jobType;
        }

        public String getDefaultCron() {
            return defaultCron;
        }

        public String getDefaultStatus() {
            return defaultStatus;
        }

        public int getBaseIntervalSeconds() {
            return baseIntervalSeconds;
        }

        public int getMinIntervalSeconds() {
            return minIntervalSeconds;
        }

        public int getMaxIntervalSeconds() {
            return maxIntervalSeconds;
        }

        public String getMisfirePolicy() {
            return misfirePolicy;
        }

        public String getRemark() {
            return remark;
        }

        public boolean isFixed() {
            return Objects.equals(ScheduleConstants.JOB_TYPE_FIXED, jobType);
        }

        public boolean isDaily() {
            return baseIntervalSeconds >= DAILY_INTERVAL_SECONDS;
        }

        public SysJob toSeedJob() {
            SysJob job = new SysJob();
            job.setJobName(jobName);
            job.setJobGroup("SYSTEM");
            job.setInvokeTarget(invokeTarget);
            job.setCronExpression(defaultCron);
            job.setMisfirePolicy(misfirePolicy);
            job.setConcurrent("1");
            job.setStatus(defaultStatus);
            job.setJobType(jobType);
            job.setRemark(remark);
            job.setCreateBy("system");
            return job;
        }
    }

    private static JobDef fixed(
            String target,
            String invokeTarget,
            String jobName,
            String defaultCron,
            int baseSeconds,
            int minSeconds,
            int maxSeconds,
            String misfirePolicy,
            String remark) {
        return new JobDef(
                target,
                invokeTarget,
                jobName,
                ScheduleConstants.JOB_TYPE_FIXED,
                defaultCron,
                ScheduleConstants.Status.NORMAL.getValue(),
                baseSeconds,
                minSeconds,
                maxSeconds,
                misfirePolicy,
                remark);
    }

    private static JobDef optional(
            String target,
            String invokeTarget,
            String jobName,
            String defaultCron,
            int baseSeconds,
            String defaultStatus,
            String remark) {
        return new JobDef(
                target,
                invokeTarget,
                jobName,
                ScheduleConstants.JOB_TYPE_OPTIONAL,
                defaultCron,
                defaultStatus,
                baseSeconds,
                0,
                0,
                ScheduleConstants.MISFIRE_DO_NOTHING,
                remark);
    }

    private static final List<JobDef> DEFS = List.of(
            fixed(
                    "assistantRecoveryTask.reconcile",
                    "assistantRecoveryTask.reconcile(20)",
                    "助手运行恢复扫描",
                    "0/30 * * * * ?",
                    30,
                    10,
                    300,
                    ScheduleConstants.MISFIRE_DO_NOTHING,
                    "按数据库租约和 fencing token 恢复到期助手运行，仅调用协调器核对，不直接重提供应商任务"),
            fixed(
                    "mediaTask.dispatch",
                    "mediaTask.dispatch",
                    "媒体任务统一调度中心",
                    "0/10 * * * * ?",
                    10,
                    5,
                    30,
                    ScheduleConstants.MISFIRE_DO_NOTHING,
                    "异步图片/视频/音频任务推进核心：到期轮询、回调超时转轮询、生命周期对账、提交僵尸收口、排队兜底拉起。停用后任务无法到达终态"),
            fixed(
                    "systemCoreTask.queueDispatchTick",
                    "systemCoreTask.queueDispatchTick",
                    "任务队列调度拍",
                    "0/2 * * * * ?",
                    2,
                    1,
                    15,
                    ScheduleConstants.MISFIRE_DO_NOTHING,
                    "驱动提取任务排队放行与并发名额回收。停用后用户任务将永久排队"),
            fixed(
                    "systemCoreTask.leaseHeartbeat",
                    "systemCoreTask.leaseHeartbeat",
                    "任务执行租约心跳",
                    "0/30 * * * * ?",
                    30,
                    10,
                    30,
                    ScheduleConstants.MISFIRE_DO_NOTHING,
                    "为执行中任务续 Redis 租约（TTL 90秒），间隔不得超过30秒，否则长任务会被误判失败并退款"),
            fixed(
                    "systemCoreTask.reapLeaselessProcessing",
                    "systemCoreTask.reapLeaselessProcessing",
                    "租约失活僵尸任务回收",
                    "0/30 * * * * ?",
                    30,
                    15,
                    300,
                    ScheduleConstants.MISFIRE_DO_NOTHING,
                    "回收进程崩溃后租约失活的 PROCESSING 僵尸任务并退款，停用后用户会被【处理中】永久卡住"),
            fixed(
                    "extractZombieReclaimTask.reclaim",
                    "extractZombieReclaimTask.reclaim()",
                    "提取僵尸任务阈值自愈",
                    "0 0/2 * * * ?",
                    120,
                    60,
                    600,
                    ScheduleConstants.MISFIRE_DO_NOTHING,
                    "按任务类型阈值清理卡死的提取任务：标记失败 + 退款 + 释放业务锁"),
            fixed(
                    "mediaTask.billingCompensate",
                    "mediaTask.billingCompensate()",
                    "媒体计费补偿",
                    "0 0/2 * * * ?",
                    120,
                    60,
                    600,
                    ScheduleConstants.MISFIRE_DO_NOTHING,
                    "推进卡在 SETTLING/REFUNDING/FROZEN 的媒体计费到终态，停用会导致用户余额冻结不释放"),
            fixed(
                    "mediaTask.extraChargeCompensate",
                    "mediaTask.extraChargeCompensate()",
                    "媒体TOKEN追补",
                    "0 0/5 * * * ?",
                    300,
                    120,
                    1800,
                    ScheduleConstants.MISFIRE_DO_NOTHING,
                    "扫描部分扣费(PARTIAL_DONE)的媒体任务，从可用余额追补差额，保证账目一致"),
            fixed(
                    "extractBillingTask.compensate",
                    "extractBillingTask.compensate()",
                    "提取计费补偿",
                    "0 0/2 * * * ?",
                    120,
                    60,
                    600,
                    ScheduleConstants.MISFIRE_DO_NOTHING,
                    "推进卡在 SETTLING/REFUNDING/FROZEN 的提取任务计费到终态，停用会导致冻结资金不释放"),
            fixed(
                    "extractBillingTask.extraChargeCompensate",
                    "extractBillingTask.extraChargeCompensate()",
                    "提取TOKEN追补",
                    "0 0/5 * * * ?",
                    300,
                    120,
                    1800,
                    ScheduleConstants.MISFIRE_DO_NOTHING,
                    "扫描部分扣费(PARTIAL_SUCCESS)的提取任务，从可用余额追补差额，保证账目一致"),
            fixed(
                    "mediaTask.ossCompensate",
                    "mediaTask.ossCompensate()",
                    "媒体OSS持久化补偿",
                    "0 0/5 * * * ?",
                    300,
                    120,
                    1800,
                    ScheduleConstants.MISFIRE_DO_NOTHING,
                    "修复已成功但 oss_url 为空的媒体任务：重试下载上游产物并落地 OSS，停用会导致用户看不到产物"),
            optional(
                    "logArchiveTask.archive",
                    "logArchiveTask.archive(10)",
                    "日志归档",
                    "0 30 3 * * ?",
                    DAILY_INTERVAL_SECONDS,
                    ScheduleConstants.Status.NORMAL.getValue(),
                    "每日归档并删除超过保留天数的操作日志/登录日志，控制日志表体量"),
            optional(
                    "moderationLogTask.cleanExpired",
                    "moderationLogTask.cleanExpired()",
                    "图片审查日志清理",
                    "0 30 3 * * ?",
                    DAILY_INTERVAL_SECONDS,
                    ScheduleConstants.Status.NORMAL.getValue(),
                    "每日清理超过保留天数的图片审查日志，防止日志表无限增长"),
            optional(
                    "assetCleanupTask.cleanExpired",
                    "assetCleanupTask.cleanExpired()",
                    "自动覆盖资产墓碑清理",
                    "0 20 3 * * ?",
                    DAILY_INTERVAL_SECONDS,
                    ScheduleConstants.Status.NORMAL.getValue(),
                    "每日清理达到保留期的自动覆盖资产墓碑及其不再被引用的对象存储文件"),
            optional(
                    "modelHealthTask.archive",
                    "modelHealthTask.archive(30)",
                    "模型健康统计归档",
                    "0 40 3 * * ?",
                    DAILY_INTERVAL_SECONDS,
                    ScheduleConstants.Status.NORMAL.getValue(),
                    "每日把超过保留天数的模型健康统计导出为本地txt存档后删除，保持统计表体量恒定"),
            optional(
                    "providerBalanceTask.tick",
                    "providerBalanceTask.tick()",
                    "Provider balance monitoring",
                    "0/30 * * * * ?",
                    30,
                    ScheduleConstants.Status.NORMAL.getValue(),
                    "按已选择供应商检查官方或模拟余额、处理余额不足事件并按配置发送提醒；模块总开关可独立关闭"),
            optional(
                    "seoSubmissionTask.tick",
                    "seoSubmissionTask.tick()",
                    "SEO 页面扫描与百度提交",
                    "0 20 2,14 * * ?",
                    43200,
                    ScheduleConstants.Status.NORMAL.getValue(),
                    "每天 02:20 与 14:20 扫描已登记的公开页面，并把待提交或到期重试 URL 批量提交百度；失败只记录 SEO 台账，不影响内容发布状态"),
            optional(
                    "mediaTask.compensate",
                    "mediaTask.compensate()",
                    "媒体补偿轮询(降级备用)",
                    "0 0/5 * * * ?",
                    300,
                    ScheduleConstants.Status.PAUSE.getValue(),
                    "旧版补偿轮询，仅作为统一调度中心失效时的降级手段，平时保持暂停"));

    public static List<JobDef> all() {
        return DEFS;
    }

    public static String normalize(String invokeTarget) {
        if (StringUtils.isEmpty(invokeTarget)) {
            return "";
        }
        return StringUtils.substringBefore(invokeTarget, "(").trim();
    }

    public static JobDef find(String invokeTarget) {
        String target = normalize(invokeTarget);
        for (JobDef def : DEFS) {
            if (Objects.equals(def.getTarget(), target)) {
                return def;
            }
        }
        return null;
    }

    public static boolean isFixed(String invokeTarget) {
        JobDef def = find(invokeTarget);
        return def != null && def.isFixed();
    }
}
