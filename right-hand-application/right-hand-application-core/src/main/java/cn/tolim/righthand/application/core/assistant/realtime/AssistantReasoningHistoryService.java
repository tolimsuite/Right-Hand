package cn.tolim.righthand.application.core.assistant.realtime;

import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.application.core.assistant.service.AssistantCoreService;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.validation.constraints.*;
import java.io.IOException;
import java.util.Map;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AssistantReasoningHistoryService {
    private final AssistantCoreService sessions;
    private final RightHandRuntimeRunMapper runs;
    private final RightHandRuntimeRunStepMapper steps;
    private final AssistantReasoningArchive archive;
    private final cn.tolim.righthand.application.core.runtime.assistant.NativeAssistantReasoningHistory nativeHistory;

    @Data
    public static class Read {
        @NotNull
        @Min(1)
        private Long sessionId;

        @NotNull
        @Min(1)
        private Long runId;

        @NotNull
        @Min(1)
        private Long stepId;

        @Pattern(regexp = "[a-f0-9]{64}")
        private String stream;

        @Min(1)
        private Long innerStepId;

        @Min(1)
        private Long skillRunId;

        @Min(0)
        @Max(1000000)
        private int offset;

        @Min(1)
        @Max(64)
        private int limit = 16;
    }

    public Map<String, Object> read(Long userId, Read request) {
        if ((request.getInnerStepId() == null) != (request.getSkillRunId() == null))
            throw new AssistantServiceException(
                    400,
                    "REASONING_PAGE_INVALID",
                    Messages.get("error.application_core.assistant.realtime.assistant_reasoning_history_service.1"),
                    null);
        var authorizedSession = sessions.authorizeSession(userId, request.getSessionId(), false);
        RightHandRuntimeRun run = runs.selectOne(new LambdaQueryWrapper<RightHandRuntimeRun>()
                .select(
                        RightHandRuntimeRun::getId,
                        RightHandRuntimeRun::getUserId,
                        RightHandRuntimeRun::getVersionDigest)
                .eq(RightHandRuntimeRun::getId, request.getRunId())
                .eq(RightHandRuntimeRun::getSessionId, request.getSessionId())
                .eq(RightHandRuntimeRun::getUserId, userId)
                .eq(RightHandRuntimeRun::getDelFlag, "0"));
        RightHandRuntimeRunStep step = run == null
                ? null
                : steps.selectOne(new LambdaQueryWrapper<RightHandRuntimeRunStep>()
                        .select(
                                RightHandRuntimeRunStep::getId,
                                RightHandRuntimeRunStep::getStepKind,
                                RightHandRuntimeRunStep::getMediaTaskId)
                        .eq(RightHandRuntimeRunStep::getId, request.getStepId())
                        .eq(RightHandRuntimeRunStep::getRunId, request.getRunId())
                        .eq(RightHandRuntimeRunStep::getDelFlag, "0"));
        if (step == null)
            throw new AssistantServiceException(
                    404,
                    "REASONING_STEP_NOT_FOUND",
                    Messages.get("error.application_core.assistant.realtime.assistant_reasoning_history_service.2"),
                    null);
        try {
            Map<String, Object> result = new java.util.LinkedHashMap<>(archive.read(
                    request.getSessionId(),
                    request.getRunId(),
                    request.getStepId(),
                    request.getStream(),
                    request.getOffset(),
                    request.getLimit(),
                    request.getInnerStepId(),
                    request.getSkillRunId()));
            Object chunks = result.get("chunks");
            boolean empty = !(chunks instanceof java.util.Collection<?> records) || records.isEmpty();
            if (Boolean.TRUE.equals(authorizedSession.getShowReasoning())
                    && request.getInnerStepId() == null
                    && empty
                    && !Boolean.TRUE.equals(result.get("hasMore"))
                    && java.util.Set.of("COMPLETE", "UNAVAILABLE").contains(result.get("status"))) {
                var recovered = nativeHistory.read(
                        run, step, request.getStream(), request.getOffset(), Math.min(16, request.getLimit()));
                if (recovered != null) result = new java.util.LinkedHashMap<>(recovered);
            }
            Map<String, String> scope = new java.util.LinkedHashMap<>(Map.of(
                    "sessionId",
                    request.getSessionId().toString(),
                    "runId",
                    request.getRunId().toString(),
                    "stepId",
                    request.getStepId().toString()));
            if (request.getInnerStepId() != null) {
                scope.put("innerStepId", request.getInnerStepId().toString());
                scope.put("skillRunId", request.getSkillRunId().toString());
            }
            result.put("scope", scope);
            return result;
        } catch (cn.tolim.righthand.support.exception.ServiceException failure) {
            throw new AssistantServiceException(
                    503,
                    "REASONING_ARCHIVE_UNAVAILABLE",
                    Messages.get("error.application_core.assistant.realtime.assistant_reasoning_history_service.3"),
                    null);
        } catch (IOException failure) {
            throw new AssistantServiceException(
                    503,
                    "REASONING_ARCHIVE_UNAVAILABLE",
                    Messages.get("error.application_core.assistant.realtime.assistant_reasoning_history_service.3"),
                    null);
        } catch (IllegalArgumentException invalid) {
            throw new AssistantServiceException(
                    400,
                    "REASONING_PAGE_INVALID",
                    Messages.get("error.application_core.assistant.realtime.assistant_reasoning_history_service.4"),
                    null);
        }
    }
}
