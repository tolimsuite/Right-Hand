package cn.tolim.righthand.application.core.runtime.assistant.recovery;

import cn.tolim.righthand.application.core.assistant.domain.RightHandAssistantSession;
import cn.tolim.righthand.application.core.assistant.mapper.RightHandAssistantSessionMapper;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AssistantRuntimeTaskIdentityResolver {
    private final RightHandMediaTaskMapper tasks;
    private final RightHandRuntimeRunStepMapper steps;
    private final RightHandRuntimeRunMapper runs;
    private final RightHandAssistantSessionMapper sessions;

    public Identity resolve(Long taskId, Long userId) {
        return resolveForWakeup(taskId, userId).identity();
    }

    public Resolution resolveForWakeup(Long taskId, Long userId) {
        if (taskId == null || userId == null) return Resolution.ineligible();
        RightHandMediaTask task = tasks.selectById(taskId);
        if (task == null
                || !Objects.equals(userId, task.getUserId())
                || !"ASSISTANT_RUNTIME_STEP".equals(task.getBizTaskType())
                || !"TEXT".equals(task.getMediaType())
                || task.getBizTaskId() == null) return Resolution.ineligible();
        RightHandRuntimeRunStep step = steps.selectById(task.getBizTaskId());
        if (step == null
                || !"0".equals(step.getDelFlag())
                || !"MAIN_AGENT".equals(step.getStepKind())
                || step.getMediaTaskId() != null && !Objects.equals(taskId, step.getMediaTaskId())
                || task.getIdempotencyKey() == null
                || !Objects.equals(task.getIdempotencyKey(), step.getIdempotencyKey())) return Resolution.ineligible();
        RightHandRuntimeRun run = runs.selectById(step.getRunId());
        if (run == null || !"0".equals(run.getDelFlag()) || !Objects.equals(userId, run.getUserId()))
            return Resolution.ineligible();
        RightHandAssistantSession session = sessions.selectById(run.getSessionId());
        if (session == null
                || !"0".equals(session.getDelFlag())
                || !"ASSISTANT".equals(session.getSessionType())
                || !Objects.equals(userId, session.getUserId())
                || !Objects.equals(run.getId(), session.getActiveRuntimeRunId())) return Resolution.ineligible();
        RightHandRuntimeRunStep latest = steps
                .selectList(new LambdaQueryWrapper<RightHandRuntimeRunStep>()
                        .select(RightHandRuntimeRunStep::getId, RightHandRuntimeRunStep::getMediaTaskId)
                        .eq(RightHandRuntimeRunStep::getRunId, run.getId())
                        .eq(RightHandRuntimeRunStep::getStepKind, "MAIN_AGENT")
                        .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                        .orderByDesc(RightHandRuntimeRunStep::getId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (latest == null || !Objects.equals(step.getId(), latest.getId())) return Resolution.ineligible();
        if (Objects.equals(taskId, step.getMediaTaskId()) && Objects.equals(taskId, run.getMediaTaskId()))
            return Resolution.resolved(new Identity(task, step, run, session));
        if (!isPendingCoordinatorLink(taskId, step, run)) return Resolution.ineligible();
        return Resolution.pendingLink();
    }

    private boolean isPendingCoordinatorLink(Long taskId, RightHandRuntimeRunStep step, RightHandRuntimeRun run) {
        if (!"RUNNING".equals(run.getStatus()) || !"WAIT_AGENT_TASK".equals(run.getNextAction())) return false;
        boolean intentLinkPending = step.getMediaTaskId() == null
                && "READY".equals(step.getStatus())
                && "NOT_SUBMITTED".equals(step.getProviderAcceptanceState());
        boolean runProjectionPending = Objects.equals(taskId, step.getMediaTaskId())
                && (("READY".equals(step.getStatus()) && "NOT_SUBMITTED".equals(step.getProviderAcceptanceState()))
                        || ("SUBMITTING".equals(step.getStatus())
                                && "SUBMITTING".equals(step.getProviderAcceptanceState())));
        if (!intentLinkPending && !runProjectionPending) return false;
        if (run.getMediaTaskId() == null) return true;
        RightHandRuntimeRunStep previous = steps
                .selectList(new LambdaQueryWrapper<RightHandRuntimeRunStep>()
                        .select(RightHandRuntimeRunStep::getId, RightHandRuntimeRunStep::getMediaTaskId)
                        .eq(RightHandRuntimeRunStep::getRunId, run.getId())
                        .eq(RightHandRuntimeRunStep::getStepKind, "MAIN_AGENT")
                        .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                        .isNotNull(RightHandRuntimeRunStep::getMediaTaskId)
                        .lt(RightHandRuntimeRunStep::getId, step.getId())
                        .orderByDesc(RightHandRuntimeRunStep::getId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        return previous != null && Objects.equals(run.getMediaTaskId(), previous.getMediaTaskId());
    }

    public enum ResolutionState {
        RESOLVED,
        PENDING_LINK,
        INELIGIBLE
    }

    public record Resolution(ResolutionState state, Identity identity) {
        static Resolution resolved(Identity identity) {
            return new Resolution(ResolutionState.RESOLVED, identity);
        }

        static Resolution pendingLink() {
            return new Resolution(ResolutionState.PENDING_LINK, null);
        }

        static Resolution ineligible() {
            return new Resolution(ResolutionState.INELIGIBLE, null);
        }
    }

    public record Identity(
            RightHandMediaTask task,
            RightHandRuntimeRunStep step,
            RightHandRuntimeRun run,
            RightHandAssistantSession session) {}
}
