package cn.tolim.righthand.application.core.media.service;

import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.media.model.MediaTaskFailureReason;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MediaTaskQueryTracker {
    private static final List<String> ACTIVE =
            List.of("PENDING", "WAIT_POLL", "WAIT_CALLBACK", "PROCESSING", "RUNNING");
    private final RightHandMediaTaskMapper tasks;
    private final TaskCompletionService completion;
    private final org.springframework.context.ApplicationEventPublisher events;

    @Transactional(rollbackFor = Exception.class)
    public boolean record(RightHandMediaTask queried, ProviderTaskResult result, int failureLimit) {
        if (failureLimit < 1) throw new IllegalArgumentException("Query failure limit must be positive");
        RightHandMediaTask current = tasks
                .selectList(new LambdaQueryWrapper<RightHandMediaTask>()
                        .eq(RightHandMediaTask::getId, queried.getId())
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (current == null
                || !ACTIVE.contains(current.getStatus())
                || !Objects.equals(current.getProviderTaskId(), queried.getProviderTaskId())) return false;
        boolean recognized = result != null
                && Boolean.TRUE.equals(result.getQuerySuccessful())
                && ("PROCESSING".equals(result.getStatus())
                        || Boolean.TRUE.equals(result.getTerminalConfirmed())
                                && List.of("SUCCEEDED", "FAILED").contains(result.getStatus()));
        int count = recognized ? 0 : Objects.requireNonNullElse(current.getQueryFailureCount(), 0) + 1;
        tasks.update(
                null,
                new LambdaUpdateWrapper<RightHandMediaTask>()
                        .eq(RightHandMediaTask::getId, current.getId())
                        .eq(RightHandMediaTask::getProviderTaskId, current.getProviderTaskId())
                        .set(RightHandMediaTask::getQueryFailureCount, count)
                        .set(RightHandMediaTask::getUpdateTime, new Date()));
        if (recognized) {
            events.publishEvent(new cn.tolim.righthand.application.core.media.event.MediaTaskUpstreamReachableEvent(
                    current.getId(), current.getStatus()));
            return false;
        }
        if (count < failureLimit) return false;
        String message = "上游连续" + count + "次查询失败，本次任务已结束并退还积分";
        return completion.completeExecutionFailure(
                current.getId(),
                current.getExecutionPermitToken(),
                current.getProviderTaskId(),
                MediaTaskFailureReason.UPSTREAM_QUERY_UNAVAILABLE,
                message,
                TaskErrorResult.of(TaskErrorCode.TASK_INTERRUPTED, message));
    }
}
