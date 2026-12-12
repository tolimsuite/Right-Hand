package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.agent.HttpToolApprovalGateway;
import cn.tolim.righthand.agent.ToolApprovalCodes;
import cn.tolim.righthand.agent.dto.ToolApprovalViewDto;
import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentGateway;
import cn.tolim.righthand.domain.task.AgentRunResult;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskCheckpoint;
import cn.tolim.righthand.domain.task.TaskFailure;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.request.web.ApiRoutes;
import cn.tolim.righthand.task.error.TaskErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@RestController
@RequestMapping(ApiRoutes.V1 + "/approvals/tool-calls")
public class ToolApprovalController {

    private static final TaskFailure RESUME_FAILED = new TaskFailure("TOOL_APPROVAL_RESUME_FAILED",
            "The run could not be resumed after the tool approval");
    private static final TaskFailure APPLY_FAILED = new TaskFailure("TOOL_APPROVAL_APPLY_FAILED",
            "The resumed operations could not be applied");

    private final TaskRepository taskRepository;
    private final AgentGateway agentGateway;
    private final CanvasOperationApplier operationApplier;
    private final TaskProgressPublisher progressPublisher;
    private final HttpToolApprovalGateway toolApprovals;

    @Autowired
    public ToolApprovalController(TaskRepository taskRepository, AgentGateway agentGateway,
                                  CanvasOperationApplier operationApplier, TaskProgressPublisher progressPublisher,
                                  @Value("${right-hand.agent.base-url:http://localhost:8000}") String agentBaseUrl,
                                  @Value("${right-hand.internal.token:}") String internalToken,
                                  @Value("${right-hand.agent.connect-timeout:5s}") Duration connectTimeout,
                                  @Value("${right-hand.agent.read-timeout:120s}") Duration readTimeout) {
        this(taskRepository, agentGateway, operationApplier, progressPublisher,
                new HttpToolApprovalGateway(restClient(connectTimeout, readTimeout), agentBaseUrl, internalToken));
    }

    ToolApprovalController(TaskRepository taskRepository, AgentGateway agentGateway,
                           CanvasOperationApplier operationApplier, TaskProgressPublisher progressPublisher,
                           HttpToolApprovalGateway toolApprovals) {
        this.taskRepository = Validate.notNull(taskRepository, "taskRepository");
        this.agentGateway = Validate.notNull(agentGateway, "agentGateway");
        this.operationApplier = Validate.notNull(operationApplier, "operationApplier");
        this.progressPublisher = Validate.notNull(progressPublisher, "progressPublisher");
        this.toolApprovals = Validate.notNull(toolApprovals, "toolApprovals");
    }

    // Mirrors the request module's agent gateway client so an approval call cannot pin a portal thread.
    private static RestClient restClient(Duration connectTimeout, Duration readTimeout) {
        Validate.notNull(connectTimeout, "connectTimeout");
        Validate.notNull(readTimeout, "readTimeout");
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(readTimeout);
        return RestClient.builder().requestFactory(factory).build();
    }

    @Operation(summary = "批准工具调用并恢复运行")
    @PostMapping("/{taskId}/{token}/approve")
    public ToolApprovalViewDto approve(@PathVariable("taskId") String taskId,
                                       @PathVariable("token") String token) {
        return decide(taskId, token, true);
    }

    @Operation(summary = "拒绝工具调用并恢复运行")
    @PostMapping("/{taskId}/{token}/reject")
    public ToolApprovalViewDto reject(@PathVariable("taskId") String taskId,
                                      @PathVariable("token") String token) {
        return decide(taskId, token, false);
    }

    private ToolApprovalViewDto decide(String rawTaskId, String token, boolean approved) {
        Id taskId = Id.of(rawTaskId);
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new BizException(TaskErrorCode.TASK_NOT_FOUND, taskId.value()));
        ToolApprovalViewDto view = approved ? toolApprovals.approve(taskId, token) : toolApprovals.reject(taskId, token);
        resume(task);
        return view;
    }

    private void resume(Task task) {
        TaskCheckpoint checkpoint = task.checkpoint();
        if (!awaitingToolApproval(task) || checkpoint == null || checkpoint.resumeToken() == null) {
            return;
        }
        Task resumed = new Task(task.taskId(), task.canvasId(), task.canvasVersion(), task.prompt(),
                task.providerId(), task.modelId(), task.options(), TaskStatus.RUNNING, null, checkpoint,
                task.attemptCount(), task.createdAt());
        taskRepository.save(resumed);
        progressPublisher.status(task.taskId(), TaskStatus.RUNNING);
        AgentRunResult result;
        try {
            result = agentGateway.runStreaming(resumed, checkpoint,
                    (channel, delta) -> progressPublisher.delta(task.taskId(), channel, delta));
        } catch (BizException failure) {
            finish(resumed, checkpoint, RESUME_FAILED);
            return;
        }
        TaskCheckpoint next = result.checkpoint() == null ? checkpoint : result.checkpoint();
        if (!result.succeeded()) {
            finish(resumed, next, result.failure());
            return;
        }
        applyResumed(resumed, result, next);
    }

    private void applyResumed(Task resumed, AgentRunResult result, TaskCheckpoint checkpoint) {
        try {
            operationApplier.apply(result.operations());
        } catch (BizException failure) {
            finish(resumed, checkpoint, APPLY_FAILED);
            return;
        }
        Task finished = resumed.withCheckpoint(checkpoint).withStatus(TaskStatus.SUCCEEDED);
        taskRepository.save(finished);
        progressPublisher.result(resumed.taskId(), result.operations());
        progressPublisher.status(resumed.taskId(), TaskStatus.SUCCEEDED);
    }

    private void finish(Task resumed, TaskCheckpoint checkpoint, TaskFailure failure) {
        Task failed = resumed.withCheckpoint(checkpoint).fail(failure);
        taskRepository.save(failed);
        progressPublisher.error(resumed.taskId(), failure.code(), failure.message());
        progressPublisher.status(resumed.taskId(), TaskStatus.FAILED);
    }

    private static boolean awaitingToolApproval(Task task) {
        return task.status() == TaskStatus.FAILED
                && ToolApprovalCodes.APPROVAL_REQUIRED.equals(task.failure().code());
    }
}
