package cn.tolim.righthand.application.core.rps.queue;

import cn.tolim.righthand.communal.integration.rocketmq.config.RocketMqConfigManager;
import cn.tolim.righthand.support.i18n.Messages;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class DualModeTaskDispatcher {
    @Resource
    private TaskQueueService taskQueueService;

    @Resource
    private RocketMqConfigManager rocketMqConfigManager;

    public boolean isMqEnabled() {
        try {
            return rocketMqConfigManager.isEnabled();
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.dual_mode_task_dispatcher.1", e.getMessage()));
            return false;
        }
    }

    public boolean dispatch(
            Long taskId,
            Long projectId,
            Long episodeId,
            Long userId,
            String modelCode,
            String taskType,
            Runnable localJob) {
        if (isMqEnabled()) {
            return taskQueueService.submitMqTask(taskId, projectId, episodeId, userId, modelCode, taskType);
        }
        return taskQueueService.submitLocalTask(taskId, projectId, episodeId, userId, modelCode, taskType, localJob);
    }

    public String resolveDispatchMode() {
        return isMqEnabled() ? MqTaskDispatchExecutor.MODE : LocalTaskDispatchExecutor.MODE;
    }

    public boolean dispatchNow(
            Long taskId,
            Long projectId,
            Long episodeId,
            Long userId,
            String modelCode,
            String taskType,
            Runnable localJob) {
        return dispatchNow(
                taskId, projectId, episodeId, userId, modelCode, taskType, localJob, resolveDispatchMode(), null);
    }

    public boolean dispatchNow(
            Long taskId,
            Long projectId,
            Long episodeId,
            Long userId,
            String modelCode,
            String taskType,
            Runnable localJob,
            String dispatchMode,
            String dispatchToken) {
        if (MqTaskDispatchExecutor.MODE.equals(dispatchMode)) {
            return taskQueueService.submitMqTaskNow(
                    taskId, projectId, episodeId, userId, modelCode, taskType, dispatchToken);
        }
        if (LocalTaskDispatchExecutor.MODE.equals(dispatchMode)) {
            return taskQueueService.submitLocalTaskNow(
                    taskId, projectId, episodeId, userId, modelCode, taskType, localJob, dispatchToken);
        }
        log.error(Messages.get("log.application_core.rps.queue.dual_mode_task_dispatcher.2", taskId, dispatchMode));
        return false;
    }
}
